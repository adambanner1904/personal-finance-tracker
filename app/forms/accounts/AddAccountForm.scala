package forms.accounts

import play.api.data.*
import play.api.data.Forms.*

case class AddAccountData(institutionId: Long, name: String)

object AddAccountForm:
  def unapply(data: AddAccountData): Option[(Long, String)] =
    Some((data.institutionId, data.name))

  val addAccountForm: Form[AddAccountData] = Form(
    mapping(
      "institutionId" -> longNumber,
      "name" -> nonEmptyText,
    )(AddAccountData.apply)(AddAccountForm.unapply)
  )
