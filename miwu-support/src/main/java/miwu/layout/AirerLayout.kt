package miwu.layout

import miwu.annotation.*
import miwu.annotation.widget.*
import miwu.widget.MotorDirectionButton
import miwu.widget.MotorDirectionButton.Direction

@Widget
@ControlPanel
@Bind<Property>("airer", "motor-control")
@LayoutChild("up", MotorDirectionButton::class, "airer", "motor-control", LayoutBindingKind.PROPERTY)
@LayoutChild("down", MotorDirectionButton::class, "airer", "motor-control", LayoutBindingKind.PROPERTY)
class AirerLayout : MotorControlLayout("up" to Direction.Up, "down" to Direction.Down)
