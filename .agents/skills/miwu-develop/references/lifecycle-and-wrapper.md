# 设备页生命周期与 Wrapper

设备页从 `app/.../ui/device/DeviceViewModel.kt` 的会话解析与 Manager 创建开始，经由 `miwu-support/.../manager/MiotDeviceManagerImpl.kt` 和 `WidgetLoader.kt` 加载运行时规格，最后由 `DeviceActivity` 按 `MiwuWidgetLayout` 的七个区域渲染组件。

## 所有权和状态流向

1. Manager 启动时通过 `SpecLoader` 加载规格与翻译，创建并配置组件，绑定 Manager，再初始化组件。`manager.state` 表达 `Idle`、`Loading`、`Ready` 和 `Failed`。每次启动使用自己的布局和组件持有列表，全部就绪后才发布；失败后可再次调用 `init()`。
2. `PropertyStore` 汇总 `(siid, piid)` 订阅并记录属性版本。`PropertyPoller` 在状态稳定时降频，连续失败时退避，电机运动时保持高频。`CommandExecutor` 串行写入同一属性，成功后回读确认，失败时恢复已知旧值。属性变化和动作结果分发给顶层 Widget，再由 `MiwuLayout` 传给相应子项；组件根据自身绑定决定如何处理。协议值格式和范围归规格层，设备行为归 Widget、Layout 和 Manager。
3. 设备页根据 `Ready.generation` 创建 Wrapper，重复接收同一批状态时保持幂等。页面不可见时 `pause()`，恢复时 `resume()`。观察 `manager.connection` 获取整批和部分属性读取异常，通过 `manager.failures` 接收写入与动作失败。配置变更时重建 Wrapper，保留当前 Manager；页面退出时解绑 Wrapper 并停止 Manager。Manager 取消自己的任务并回收顶层组件，父布局负责回收子项。轮询、延迟写入和旧响应不能跨到下一次启动。

## 新增或修改 Wrapper

- 以 `SwitchBarWrapper` 的写法为例，在 `initWrapper()` 中完成初始展示并接入点击，在 `onUpdateValue()` 中只渲染状态，避免从回调再次写设备。Wrapper 完成初始化后才订阅，并回放 Widget 最近的值。组件业务若需要识别状态或协调子项，应进入 Widget 或 Layout。
- 复合 Wrapper 从 `MiwuLayout` 的 `children` 取已经绑定的子项。按 `CurtainLayoutWrapper` 与 `AirerLayoutWrapper` 渲染；不要在多个入口重复创建同一个子 View 或观察者。
- 只在 Wrapper 中保存 View 引用。独立销毁 Wrapper 时解绑其观察者与监听资源，不销毁可能仍被同一设备页运行时使用的 Widget。UI 状态变更要遵循页面生命周期与主线程边界。

验证时覆盖启动失败后重试、stop 后旧加载返回、页面重建且布局只渲染一次、同一属性连续写入、规格中缺少子项等场景。设备协调可用 JVM 测试与 Mock 验证，View 与页面重建补设备或模拟器验证。
