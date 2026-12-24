# Mock 设备清单

`app/mock-devices.yaml` 是 Debug Mock 模式使用的代表性设备目录。清单中的 `specType` 使用仓库适配测试和 released 规格快照中已经出现的完整 MIoT device URN，处理器会把它们转换成 `GeneratedMockDevices.devices`，因此设备页仍然使用原有的 `MockMiotDevice` 生成契约。

## 类别

| `category` | 覆盖的运行逻辑 |
| --- | --- |
| `control` | 开关、插座、继电器和插卡开关的写入与回读 |
| `environment` | 空调伴侣、除湿机、加湿器、新风机、暖器、温控器、香薰机、风扇和空气净化器 |
| `media` | 音箱、电视、投影仪、机顶盒和功放的音量、播放状态与动作 |
| `sensor` | 门窗、移动、存在、水浸、烟雾、燃气、光照、温湿度和空气读数 |
| `appliance` | 洗衣机、冰箱分区、干衣机、洗碗机、空气炸锅和净水器 |
| `motor` | 窗帘和开窗器的方向、位置、暂停与状态回读 |
| `cleaning` | 扫地机的状态、暂停、回充与电量，基站的手动集尘、自动集尘与滤芯寿命 |

`category` 和 `description` 会生成到 `GeneratedMockDevices.categories` 与 `GeneratedMockDevices.descriptions`，原有的 `devices`、`rooms` 和 `MockMiotDevice` 调用保持兼容。旧清单省略 `category` 或 `description` 时，处理器分别使用 `other` 和空值。

## YAML 约束

- 根节点只允许 `enabled` 和 `devices`，`devices` 使用两空格列表和四空格字段。
- 每个设备必须有 `name`、`did`、`model` 和完整的 `specType`。
- `did` 必须以 `mock-` 开头并且不能重复。
- `specType` 必须符合 `urn:miot-spec-v2:device:*` 的 released URN 结构。
- `isOnline`、`mac` 和 `uid` 会在生成前校验，错误会报告 YAML 行号。
- 字符串支持单引号、双引号和行尾注释。缩进使用空格。

验证 Mock 清单和生成结果时运行：

```sh
jdk21 && ./gradlew :miwu-support-processor:jvmTest :app:compileDebugKotlin
```
