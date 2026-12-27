# 设备适配审计

本文件记录公开 MIoT released 实例的离线回放结果。审计使用 16,749 个实例规格，逐个经过 `WidgetLoader` 和当前设备注册表加载。

| 指标 | 结果 |
| --- | ---: |
| released 实例 | 16,749 |
| 至少加载一个控件的实例 | 15,552 |
| 没有可安全展示控件的实例 | 1,197 |
| 已注册设备类型 | 163 / 178 |
| 规格解析异常 | 0 |

## 未注册类型

以下 15 类在公开目录中存在，但当前规格样本没有确认的云端只读读数或低风险控制。它们包含 BLE、事件型、厂商私有数据、配网信息或高风险动作，暂不创建伪控件。

`ab-wheel`、`analyzer`、`ble-speaker`、`breast-pump`、`cooler`、`dumbbell`、`fitting`、`hair-drier`、`hand-dryer`、`ir-remote-control`、`kitchen-scale`、`module`、`photography-video`、`suitcase`、`uwb`

## 仍有空页的已注册类型

空页主要集中在规格只提供 BLE 或厂商扩展的型号，数量较多的类型包括 `scale`、`remote-control`、`massager`、`gateway`、`toilet`、`diffuser`、`rangefinder`、`motor-controller`、`insect-killer`、`humidifier`、`camera` 和 `pet-toy`。这些类型中仍有可解释读数的型号会逐步按完整服务 URN、属性 URN、云端 `read` 权限和来源字段放行。仅声明 `gatt-access`、通知事件、字符串密钥、图像流或私有动作的规格保持空白。

## 本轮已覆盖

- 追踪器电量、计时器读数和宠物玩具的灯光与宠物检测状态
- 人体移动、水浸、布防模式和特定型号温度读数
- 厨电、电饭煲、空气炸锅、电动牙刷及电池来源校验
- 便携风扇的充电状态
- 冰箱在缺少实测温度时的分区设定温度，具有实测温度时优先显示实测温度
- 规格扫描对动作 `out: null` 和缺少 `format` 的兼容处理

## 结果边界

该审计是规格回放，不代表每个账号和真机都支持相同能力。实际控件仍取决于设备型号、云端权限、设备在线状态和 MIoT 服务返回。
