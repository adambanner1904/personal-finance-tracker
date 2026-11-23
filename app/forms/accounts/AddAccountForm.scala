package forms.accounts

import play.api.data.*
import play.api.data.Forms.*

case class AddAccountData(institutionId: Long, name: String, category: models.Category)

object AddAccountForm:
  def unapply(data: AddAccountData): Option[(Long, String, models.Category)] =
    Some((data.institutionId, data.name, data.category))

  val addAccountForm: Form[AddAccountData] = Form(
    mapping(
      "institutionId" -> longNumber,
      "name" -> nonEmptyText,
      "category" -> models.Category.formMapping,
    )(AddAccountData.apply)(AddAccountForm.unapply)
  )
