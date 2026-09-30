package forms.accounts

import play.api.data.*
import play.api.data.Forms.*

case class RenameAccountData(name: String)

object RenameAccountForm:
  def unapply(data: RenameAccountData): Option[String] = Some(data.name)

  val renameAccountForm: Form[RenameAccountData] = Form(
    mapping(
      "name" -> nonEmptyText,
    )(RenameAccountData.apply)(RenameAccountForm.unapply)
  )
