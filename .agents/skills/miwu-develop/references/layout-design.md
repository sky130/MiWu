# 设计复合布局

| 类型 | 职责 |
| --- | --- |
| `miwu.support.MiwuLayout<T>` | 一个复合 Widget，持有子 Widget，汇总属性订阅，协调状态和操作，随设备运行时初始化与回收。可在 JVM 上使用 |
| `miwu.support.layout.MiwuWidgetLayout` | 设备页的顶层 Widget 分区：Header、HeaderPanel、ControlPanel、Body、FooterPanel、Footer、Unknown。Manager 按批次构建并发布容器，页面按区域遍历组件 |
| `miwu.android.wrapper.base.MiwuLayoutWrapper` | 读取已创建的子 Widget 并组织 Android View，负责控件渲染和手势接入 |

## 声明并协调子组件

1. 选一个明确的主属性或动作，用 `@Bind<Property>` 或 `@Bind<Action>` 确定父布局遇到哪条规格时创建。父布局 `@Widget`、区域注解和设备 `@Widgets` 的写法与顶层普通组件相同。
2. 每个子项用 `@LayoutChild(name, widget, service, item, kind)` 绑定具体规格，指定 `LayoutBindingKind.PROPERTY` 或 `ACTION`。名称在当前父布局内唯一。普通子项用无参 `@Widget`，可省略顶层 `@Bind`。嵌套 `MiwuLayout` 的主绑定必须与父级声明的服务、项目和种类一致，KSP 会检查循环引用。只作为子项时不加入设备 `@Widgets`。布局和子项不能使用 `@ValueList`。
3. 运行时通过 `LayoutRegistry` 为当前规格创建并绑定子项。布局的 `children` 是有序只读映射，使用 `childAs<FooWidget>(name)` 按类型查找，或用 `child(name)` 访问已解析的实例；规格缺项时返回 `null`，Wrapper 只展示存在的组件。绑定与父布局同名的服务时使用父布局所在实例；绑定其他服务时只接受唯一匹配。
4. 在 `MiwuLayout.init()` 按需注册用于协调的可读属性和动作，通过 `onPropertyChanged` 或 `onActionCompleted` 更新子组件。子组件用 `publishValue()` 通知观察者，用 `update()` 或 `action()` 处理控制。Manager 跟踪顶层组件，布局递归汇总属性键并分发设备响应，子项不再单独进入页面区域或 Manager 的顶层持有列表。
5. `AirerLayout` 和 `CurtainLayout` 用 `MotorControlLayout` 将设备状态分发给 `MotorDirectionButton`。按钮根据子规格的枚举选择命令与暂停能力；有无命令及状态变化独立于 View 测试。Android Wrapper 读取按钮状态并转发点击，设备控制规则保留在支持层。

## 对照米家官方 Home Assistant 集成

[XiaoMi/ha_xiaomi_home](https://github.com/XiaoMi/ha_xiaomi_home) 的 [`miot_spec.py`](https://github.com/XiaoMi/ha_xiaomi_home/blob/75b3acb6325a3a8d295688b13904737d6738a6a5/custom_components/xiaomi_home/miot/miot_spec.py) 可用于核对规格实例、属性约束和动作参数的模型；[`miot_device.py`](https://github.com/XiaoMi/ha_xiaomi_home/blob/75b3acb6325a3a8d295688b13904737d6738a6a5/custom_components/xiaomi_home/miot/miot_device.py) 可用于理解设备协调与上层实体的边界。对照公开规范和 MiWu 的 API，自行实现并用实际规格验证。[许可](https://github.com/XiaoMi/ha_xiaomi_home/blob/75b3acb6325a3a8d295688b13904737d6738a6a5/LICENSE.md) 限制将授权作品用于其他 App，不将其实现移植到本项目。
