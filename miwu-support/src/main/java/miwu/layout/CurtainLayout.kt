package miwu.layout

import miwu.annotation.*
import miwu.annotation.widget.*
import miwu.widget.MotorDirectionButton
import miwu.widget.MotorDirectionButton.Direction

@Widget
@ControlPanel
@Bind<Property>("curtain", "motor-control")
@LayoutChild("open", MotorDirectionButton::class, "curtain", "motor-control", LayoutBindingKind.PROPERTY)
@LayoutChild("close", MotorDirectionButton::class, "curtain", "motor-control", LayoutBindingKind.PROPERTY)
class CurtainLayout : MotorControlLayout("open" to Direction.Open, "close" to Direction.Close)
