package forms.accounts

import play.api.data.*
import play.api.data.Forms.*

case class RenameAccountData(name: String, category: models.Category)

object RenameAccountForm:
  def unapply(data: RenameAccountData): Option[(String, models.Category)] = Some((data.name, data.category))

  val renameAccountForm: Form[RenameAccountData] = Form(
    mapping(
      "name" -> nonEmptyText,
      "category" -> models.Category.formMapping,
    )(RenameAccountData.apply)(RenameAccountForm.unapply)
  )
