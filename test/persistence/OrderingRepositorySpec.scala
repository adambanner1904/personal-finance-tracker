package persistence

import basespecs.DbSpec
import cats.syntax.all.*
import implicits.Repository.*
import models.ReorderResult
import org.typelevel.doobie.ConnectionIO
import org.typelevel.doobie.free.connection as FC
import org.typelevel.doobie.implicits.*

import java.util.concurrent.{CountDownLatch, TimeUnit}
import scala.concurrent.{Await, Future}
import scala.concurrent.duration.*

class OrderingRepositorySpec extends DbSpec:
  private lazy val institutions = inject[InstitutionRepository]
  private lazy val accounts     = inject[AccountRepository]

  private def institutionPositions(user: Long) =
    sql"select id, sort_order from institutions where user_id = $user order by sort_order"
      .query[(Long, Long)]
      .to[List]
      .execute

  private def accountPositions(bank: Long) =
    sql"select id, sort_order from accounts where institution_id = $bank order by sort_order"
      .query[(Long, Long)]
      .to[List]
      .execute

  "Saved ordering" should {
    "retain archived slots, rename independently and append after all institution positions" in {
      val user   = insertTestUser()
      val first  = institutions.insert("Z Bank", user).execute.value
      val hidden = institutions.insert("Hidden", user).execute.value
      val last   = institutions.insert("A Bank", user).execute.value
      institutions.archive(hidden, user).execute
      institutions.reorder(user, List(last, first)).execute shouldBe ReorderResult.Saved(
        List(last, first),
      )
      institutionPositions(user) shouldBe List(last -> 1L, hidden -> 2L, first -> 3L)
      institutions.rename(last, user)("ZZ Renamed").execute
      institutions.list(user).execute.map(_.id) shouldBe List(last, first)
      val appended = institutions.insert("New", user).execute.value
      institutionPositions(user).last shouldBe (appended -> 4L)
      institutions.unarchive(hidden, user).execute
      institutions.list(user).execute.map(_.id) shouldBe List(last, hidden, first, appended)
    }

    "retain archived account slots and append within the correct institution" in {
      val user   = insertTestUser()
      val bank   = institutions.insert("Bank", user).execute.value
      val first  = accounts.insert(bank, user, "Savings", models.Category.LiquidCapital).execute.value
      val hidden = accounts.insert(bank, user, "ISA", models.Category.LiquidCapital).execute.value
      val last   = accounts.insert(bank, user, "Current", models.Category.LiquidCapital).execute.value
      accounts.archive(hidden, user).execute
      accounts.reorder(bank, user, List(last, first)).execute shouldBe ReorderResult.Saved(
        List(last, first),
      )
      accountPositions(bank) shouldBe List(last -> 1L, hidden -> 2L, first -> 3L)
      accounts.update(last, user, "ZZ Renamed", models.Category.LiquidCapital).execute shouldBe true
      val appended = accounts.insert(bank, user, "New", models.Category.LiquidCapital).execute.value
      accountPositions(bank).last shouldBe (appended -> 4L)
      accounts.unarchive(hidden, user).execute
      accounts.list(user).execute.map(_.account.id) shouldBe List(last, hidden, first, appended)
      // Archiving the complete group and restoring it must not reset positions.
      List(first, hidden, last, appended).foreach(id => accounts.archive(id, user).execute)
      institutions.archive(bank, user).execute
      institutions.unarchive(bank, user).execute
      List(first, hidden, last, appended).foreach(id => accounts.unarchive(id, user).execute)
      accounts.list(user).execute.map(_.account.id) shouldBe List(last, hidden, first, appended)
    }

    "roll back an entire reorder when its transaction fails" in {
      val user               = insertTestUser()
      val first              = institutions.insert("First", user).execute.value
      val second             = institutions.insert("Second", user).execute.value
      val a                  = accounts.insert(first, user, "A", models.Category.LiquidCapital).execute.value
      val b                  = accounts.insert(first, user, "B", models.Category.LiquidCapital).execute.value
      val beforeInstitutions = institutionPositions(user)
      val beforeAccounts     = accountPositions(first)
      val failure            = institutions.reorder(user, List(second, first)) *>
        accounts.reorder(first, user, List(b, a)) *>
        sql"select 1 / 0".query[Int].unique
      scala.util.Try(failure.execute).isFailure shouldBe true
      institutionPositions(user) shouldBe beforeInstitutions
      accountPositions(first) shouldBe beforeAccounts
    }

    "serialize concurrent appends without assigning duplicate positions" in {
      val user  = insertTestUser()
      val banks = Await.result(
        Future.sequence(
          List("One", "Two").map(name => Future(institutions.insert(name, user).execute.value)),
        ),
        15.seconds,
      )
      institutionPositions(user).map(_._2) shouldBe List(1L, 2L)
      val ids = Await.result(
        Future.sequence(
          List("A", "B").map(name => Future(accounts.insert(banks.head, user, name, models.Category.LiquidCapital).execute.value)),
        ),
        15.seconds,
      )
      accountPositions(banks.head).map(_._1).toSet shouldBe ids.toSet
      accountPositions(banks.head).map(_._2) shouldBe List(1L, 2L)
    }

    "hold the same owner lock for reorders, appends, archival and restoration" in {
      val user    = insertTestUser()
      val bank    = institutions.insert("Bank", user).execute.value
      val other   = institutions.insert("Other", user).execute.value
      val a       = accounts.insert(bank, user, "A", models.Category.LiquidCapital).execute.value
      val b       = accounts.insert(bank, user, "B", models.Category.LiquidCapital).execute.value
      val ready   = new CountDownLatch(1)
      val release = new CountDownLatch(1)
      val saving  = Future {
        (for
          result <- accounts.reorder(bank, user, List(b, a))
          _      <- FC.delay {
            ready.countDown()
            if !release.await(10, TimeUnit.SECONDS) then
              throw new IllegalStateException("Timed out waiting for reorder release")
          }
        yield result).execute
      }
      try
        ready.await(10, TimeUnit.SECONDS) shouldBe true
        val mutations: List[ConnectionIO[Unit]] = List(
          institutions.reorder(user, List(other, bank)).void,
          institutions.insert("New", user).void,
          institutions.archive(other, user).void,
          institutions.unarchive(other, user).void,
          accounts.insert(bank, user, "New", models.Category.LiquidCapital).void,
          accounts.reorder(bank, user, List(a, b)).void,
          accounts.archive(a, user).void,
          accounts.unarchive(a, user).void,
        )
        for mutation <- mutations do
          val blocked =
            scala.util.Try((sql"SET LOCAL lock_timeout = '200ms'".update.run *> mutation).execute)
          blocked.isFailure shouldBe true
          blocked.failed.get.asInstanceOf[java.sql.SQLException].getSQLState shouldBe "55P03"
      finally release.countDown()
      Await.result(saving, 15.seconds) shouldBe ReorderResult.Saved(List(b, a))
      accountPositions(bank).map(_._1) shouldBe List(b, a)
    }
  }
