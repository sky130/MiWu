package miwu.annotation

import miwu.annotation.basic.Widget
import kotlin.reflect.KClass

@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.SOURCE)
@Repeatable
annotation class LayoutChild(
    val name: String,
    val widget: KClass<out Widget>,
    val service: String,
    val item: String,
    val kind: LayoutBindingKind,
)

enum class LayoutBindingKind { PROPERTY, ACTION }
