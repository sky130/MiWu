# 注解与生成契约

实现前对照 `miwu-support-annotation` 源码，修改后读对应模块 `build/generated/ksp/` 的产物来定位失败。键、构造签名或生成内容应由源码和处理器修复。

| 源码入口 | 生成内容 | 约定 |
| --- | --- | --- |
| `@Device` | `DeviceRegistry` | key 是设备 URN 的 `name`。`@Widgets` 在运行时读取，列出设备允许的顶层组件 |
| `@Widget`、`@Bind<Property>`、`@Bind<Action>` | `PropertyRegistry`、`ActionRegistry` | 每个 `(service name, item name)` 在相应 Registry 只有一个类型，组件可无参构造 |
| `@LayoutChild` | `LayoutRegistry` | 父布局类映射有序子项绑定。各自按属性或动作解析，子名称唯一；相同规格可派生不同用途的子组件 |
| `@Wrapper` | `WrapperRegistry` | 每个 Widget 只注册一个 Wrapper。生成代码传入 `(Context, 具体 Widget)`，兼容可接收该组件的 `MiwuWidget<T>` 构造器，由 Kotlin 校验参数类型 |
| `@Mock`、`app/mock-devices.yaml` | `MockRegistry`、`GeneratedMockDevices` | 用于指定设备的控制模拟和 App 的 Mock 入口 |
| `miwu.spec.enabled`、`miwu-support/icons.txt` | `miwu.spec.MiotSpec`、`Icons` | 分别维护规格来源、图标映射和 Android drawable。测试编译复用主模块的规格与图标 |

- `@Bind<Property>("*", "*")` 是字面键。运行时按服务名和属性或动作名精确查找，不能用通配符兜底。重复绑定同一个键可能被后一项覆盖，加入前搜索现有映射。`Property` 和 `Action` 是 `@Bind` 的类型标记；新实现不沿用旧的 `@Service`、`@Property`、`@Action` 写法。
- `@ValueList` 是运行时注解。默认按 `value-list` 中归一化后不同的枚举值各创建一个实例，并注入该项的描述和默认值；`pointTo` 指定另一个组件时按该类型继续创建。加载器拒绝 `pointTo` 循环；需要单个组件显示或处理全部枚举时，在组件中读取 `valueList`。
- 区域有 `@Header`、`@HeaderPanel`、`@ControlPanel`、`@Body`、`@FooterPanel`、`@Footer`，顶层最多一个；未标注时归 `Unknown`。`@LayoutChild` 只描述父布局内部，不注册成顶层位置。
