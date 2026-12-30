package miwu.annotation.widget

/** 优先显示 order 较小的控件，同序保留设备规格中的排列。 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class ControlPanel(val order: Int = 0)
