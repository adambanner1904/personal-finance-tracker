package forms.snapshots

import play.api.data.*
import play.api.data.Forms.*

import java.time.LocalDate
import scala.util.Try

case class SnapshotEntryData(accountId: Long, balance: BigDecimal)

object SnapshotEntryData:
  def unapply(data: SnapshotEntryData): Option[(Long, BigDecimal)] =
    Some((data.accountId, data.balance))

case class SnapshotFormData(date: LocalDate, notes: Option[String], entries: Seq[SnapshotEntryData])

// Loading accepts raw amounts without applying save-time numeric validation.
case class SnapshotLoadEntryData(accountId: String, balance: String)
case class SnapshotLoadData(
  date: LocalDate,
  notes: Option[String],
  entries: Seq[SnapshotLoadEntryData],
)

object AddSnapshotForm:
  val loadSnapshotForm: Form[SnapshotLoadData] = Form(
    mapping(
      "date"    -> localDate("yyyy-MM-dd"),
      "notes"   -> optional(text),
      "entries" -> seq(
        mapping(
          "accountId" -> text,
          "balance"   -> text,
        )(SnapshotLoadEntryData.apply)(data => Some((data.accountId, data.balance))),
      ),
    )(SnapshotLoadData.apply)(data => Some((data.date, data.notes, data.entries))),
  )

  def unapply(data: SnapshotFormData): Option[(LocalDate, Option[String], Seq[SnapshotEntryData])] =
    Some((data.date, data.notes, data.entries))

  def addSnapshotForm(today: LocalDate): Form[SnapshotFormData] = Form(
    mapping(
      "date" -> text
        .verifying(
          "Enter a valid date in yyyy-MM-dd format.",
          value => Try(LocalDate.parse(value)).isSuccess,
        )
        .transform[LocalDate](value => LocalDate.parse(value), _.toString)
        .verifying("Date must be today or earlier.", date => !date.isAfter(today)),
      "notes"   -> optional(text),
      "entries" -> seq(
        mapping(
          "accountId" -> longNumber,
          "balance"   -> bigDecimal
            .verifying("Use at most two decimal places.", _.scale <= 2)
            .verifying(
              "Balance is outside the supported range.",
              value => value.abs <= BigDecimal("999999999999.99"),
            ),
        )(SnapshotEntryData.apply)(SnapshotEntryData.unapply),
      ),
    )(SnapshotFormData.apply)(AddSnapshotForm.unapply),
  )
