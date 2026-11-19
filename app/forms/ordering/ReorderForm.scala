package forms.ordering

import play.api.data.Form
import play.api.data.Forms.*

object ReorderForm:
  val form: Form[Seq[Long]] = Form(single("ids" -> seq(longNumber(min = 1))))
