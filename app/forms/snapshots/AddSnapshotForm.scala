package forms.snapshots

import play.api.data.*
import play.api.data.Forms.*

import java.time.LocalDate


case class SnapshotEntryData(accountId: Long, balance: BigDecimal)

object SnapshotEntryData:
  def unapply(data: SnapshotEntryData): Option[(Long, BigDecimal)] =
    Some((data.accountId, data.balance))

case class SnapshotFormData(date: LocalDate, notes: Option[String], entries: Seq[SnapshotEntryData])

object AddSnapshotForm:
  def unapply(data: SnapshotFormData): Option[(LocalDate, Option[String], Seq[SnapshotEntryData])] =
    Some((data.date, data.notes, data.entries))

  val addSnapshotForm: Form[SnapshotFormData] = Form(
    mapping(
      "date" -> localDate("yyyy-MM-dd"),
      "notes" -> optional(text),
      "entries" -> seq(
        mapping(
          "accountId" -> longNumber,
          "balance" -> bigDecimal
        )(SnapshotEntryData.apply)(SnapshotEntryData.unapply)
      )
    )(SnapshotFormData.apply)(AddSnapshotForm.unapply)
  )
