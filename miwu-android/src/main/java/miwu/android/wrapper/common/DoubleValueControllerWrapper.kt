package miwu.android.wrapper.common

import android.content.Context
import miwu.annotation.Wrapper
import miwu.widget.DoubleValueController

@Wrapper(DoubleValueController::class)
class DoubleValueControllerWrapper(context: Context, widget: DoubleValueController) :
    NumericControlWrapper<Double>(context, widget)
