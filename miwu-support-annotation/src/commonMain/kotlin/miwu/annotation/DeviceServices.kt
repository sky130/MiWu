package miwu.annotation

/** 只加载设备同名主服务和显式列出的附属服务，避免复合设备误用其他服务的控制键。 */
@Target(AnnotationTarget.CLASS)
@Retention(AnnotationRetention.RUNTIME)
annotation class DeviceServices(vararg val additional: String)
