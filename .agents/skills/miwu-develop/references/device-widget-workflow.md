# 接入设备与组件

接到型号后，先把实例规格整理成「服务 / 属性或动作 / 访问能力 / 现有组件 / 缺口」。例如灯具的 `light/on` 是布尔属性，用已有 `SwitchBar`；需要根据 `curtain/status` 协调 `curtain/motor-control` 时，参考 `CurtainLayout` 和 `MotorControlLayout`。

## 新增或复用 MiwuDevice

1. 先在 `miwu-support/src/main/java/miwu/device/` 查 `@Device(设备类型名称)`。同类型的新型号优先复用注册，只有规格明确需要时才扩充组件。运行时按具体规格筛选 `@Widgets` 支持的绑定，每个型号不需要独立设备类。
2. 新类型参照 `Light.kt` 或 `Curtain.kt`：声明 `@Device("…")`、`@Widgets(FooWidget::class, …)` 并继承 `MiwuDevice`。`MiwuDevice` 是注册标记，Manager 通过 `DeviceRegistry` 找到类并读取 `@Widgets`，无需在设备构造器里写初始化或控制逻辑。
3. 顶层 `@Widgets` 只列设备支持的独立组件和父布局。`@LayoutChild` 声明的组件由父布局持有。规格不含绑定项时，检查是否应保持缺省或增加有依据的兼容分支。

## 编写 MiwuWidget 与 Wrapper

1. 在 `miwu-support/src/main/java/miwu/widget/` 复用现有 `MiwuWidget<T>` 写法：无参 `@Widget`，按组件发布的状态选 `T`，用 `@Bind<Property>(服务名, 属性名)` 或 `@Bind<Action>(服务名, 动作名)` 绑定。顶层组件最多声明一个区域注解，例如 `@HeaderPanel`；没有区域的顶层组件归 `Unknown`。
2. 属性组件通过 `update(value)` 写入，动作组件通过 `action(vararg input)` 执行；按 `allowRead`、`allowWrite`、`allowNotify` 约束交互，读设备回传值更新展示。涉及枚举时先确定是让一个组件管理 `valueList`，还是用 `@ValueList` 展开；优先用 `valueRangeOrNull`、`valueStepOrNull` 和 `defaultValueOrNull`。需要范围、枚举或特定格式时，在 `accepts(property)` 里检查，无效规格只跳过对应组件。开关、滑条和数值组件分别可复用 `SwitchControl`、`SeekbarControl` 和 `NumericControl`。连续加减或切换时用 `updateRelative` 依据已排队的目标值计算下一次写入。
3. 在 `miwu-android/src/main/java/miwu/android/wrapper/` 对照 `SwitchBarWrapper.kt`、`IntSeekbarWrapper.kt`：`@Wrapper(FooWidget::class)` 优先使用 `(Context, FooWidget)` 主构造器，通用控件也可接收 `MiwuWidget<T>`，使用现有 Android Wrapper 基类和 ViewBinding。区域、规格和控制由支持层提供，视图、点击和展示由 Wrapper 负责。
4. 优先复用 `Icons`。新增图标时按 `miwu-support/icons.txt` 的现有映射和 `miwu-android/src/main/res/drawable` 的 `ic_*` 资源接入；Widget 用 `override val icon get() = Icons.Foo`，避免构造时提前访问尚未注入的图标。

## Mock 与验证

- `app/mock-devices.yaml` 参照已有设备填写型号、完整 `specType` 和示例 DID，不使用真实账号或设备标识。Mock 设备清单用于页面入口，规格仍要有来源；需要控制模拟行为时，参照 `CurtainMockClient` 与 `@Mock(CurtainMockClient::class)`，验证状态、写入和动作回传。
- 先编译相关模块确认注册和图标生成，再使用 Mock 或真实设备检查可读属性、用户可执行的操作、只读和缺失能力、页面退出与重新进入。有型号差异时至少核对一个具备能力和一个缺少能力的样例。
