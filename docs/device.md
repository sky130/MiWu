# 设备支持情况

米屋通过 MIoT 设备类型和服务能力加载控件。设备类型相同并不代表所有品牌和型号都拥有完全相同的属性，因此下表描述的是当前仓库已经覆盖并完成 Mock 验证的代表性设备。

> [!NOTE]
> 设备是否能正常控制还取决于设备型号、MIoT 规格、账号权限和云端接口。表格中的“代表型号”用于说明测试覆盖范围，不表示米屋只支持这些型号。

## 已验证的设备类型

| 分类 | 设备类型 | 主要能力 | 代表型号 |
| --- | --- | --- | --- |
| 控制设备 | 灯具 | 开关、亮度调节 | `bull.light.jld01` |
| 控制设备 | 多路开关 | 多路开关状态与写入回读 | `xiaomi.switch.pro3` |
| 控制设备 | 插座 | 电源控制、耗电量读取 | `cuco.outlet.cp5prd` |
| 控制设备 | 继电器 | 开关控制 | `bymiot.relay.wlv1` |
| 控制设备 | 插卡开关 | 插卡状态、电源控制 | `ppe.card-switch` |
| 环境设备 | 除湿机 | 除湿目标、风挡、环境读数 | `nwt.derh.n23l` |
| 环境设备 | 加湿器 | 加湿目标、风挡控制 | `zjcskj.humidifier.v1` |
| 环境设备 | 米家空调伴侣 2 | 电源、模式、目标温度、风量 | `lumi.acpartner.mcn02` |
| 环境设备 | 新风机 | 电源、多档风量 | `htjg.air-fresh.180nr` |
| 环境设备 | 暖器 | 电源、目标温度 | `lsg.heater.zpst26` |
| 环境设备 | 温控器 | 温控目标、模式、风量 | `linp.thermostat.th113` |
| 环境设备 | 香薰机 | 电源控制 | `xiaomi.diffuser.03wh` |
| 环境设备 | 风扇 | 无级调速、直吹风、自然风、左右摇头 | `dmaker.fan.p10` |
| 环境设备 | 空气净化器 | 空气质量、温湿度、净化模式、三档风速 | `zhimi.airpurifier.ma4` |
| 媒体设备 | 音箱 | 音量、静音、播放状态 | `xiaomi.wifispeaker.qh2p` |
| 媒体设备 | 电视 | 播放状态、音量控制 | `xiaomi.television.rmah1` |
| 媒体设备 | 投影仪 | 亮度、音量、静音控制 | `dangb.projector.dbs9um` |
| 媒体设备 | 机顶盒 | 音量、播放状态 | `xiaomi.tv-box.5b1` |
| 媒体设备 | 功放 | 电源、音量、静音控制 | `vidon.amplifier.wd2` |
| 传感器 | 门窗传感器 | 门窗开合状态 | `xiaomi.magnet.03` |
| 传感器 | 燃气传感器 | 燃气告警状态 | `lumi.gas-sensor.acn02` |
| 传感器 | 烟雾传感器 | 烟雾告警状态 | `bkxh.smoke-sensor.s1` |
| 传感器 | 人体移动传感器 | 移动状态、人体检测 | `lumi.motion-sensor.aq2` |
| 传感器 | 人体存在传感器 | 人体存在状态 | `bymiot.occupancy-sensor.gl` |
| 传感器 | 水浸传感器 | 水浸告警状态 | `yutai.submersion-sensor.sj01` |
| 传感器 | 光照传感器 | 光照强度读取 | `lumi.illumination-sensor.mgl01` |
| 传感器 | 空气监测器 | 空气质量、环境读数 | `gvhome.air-monitor.jq01` |
| 传感器 | 温湿度传感器 | 温度、相对湿度读取 | `xiaomi.temperature-humidity.3prog` |
| 家电 | 洗衣机 | 洗涤状态、剩余时间 | `mibx5.washer.f30vn` |
| 家电 | 冰箱 | 冷藏室、冷冻室温度读取 | `midjd.fridge.bf08s` |
| 家电 | 干衣机 | 干衣状态、剩余时间 | `bshcn.dryer.a6a00w` |
| 家电 | 洗碗机 | 洗碗状态、剩余时间 | `bshcn.dishwasher.hx66kc` |
| 家电 | 空气炸锅 | 程序状态、剩余时间 | `xiaomi.air-fryer.maf16` |
| 家电 | 净水器 | 工作状态、TDS 读取 | `xiaomi.water-purifier.lx47` |
| 电机设备 | 窗帘 | 开合、暂停、位置控制 | `dooya.curtain.mg` |
| 电机设备 | 开窗器 | 方向、位置、状态回读 | `hopo.window-opener.hb02` |
| 清洁设备 | 扫地机 | 清扫状态、暂停、回充、模式 | `xiaomi.vacuum.pv32gl` |
| 清洁设备 | 扫地机基站 | 工作状态、手动集尘、自动集尘、电量、滤芯寿命 | `xiaomi.vacuum-cleaner.g40m` |

## 当前覆盖范围

| 项目 | 数量 | 说明 |
| --- | ---: | --- |
| 已验证设备类型 | 38 | 来自 `app/mock-devices.yaml` 的启用设备样例 |
| Mock 分类 | 7 | 控制设备、环境设备、媒体设备、传感器、家电、电机设备、清洁设备 |
| 控件覆盖 | 开关、按钮、文本、读数、滑块、模式、媒体控制 | 根据设备规格动态组合，不同型号的实际控件可能不同 |

## 已注册的扩展类型

米屋的设备适配层还注册了更多通用 MIoT 类型，例如门锁、摄像头、门铃、路由器、宠物喂食器、体重秤、汽车设备和可穿戴设备。这些类型可以被框架识别并尝试加载通用读数控件，但当前没有全部纳入 Mock 设备清单，因此不在“已验证的设备类型”表中承诺完整控制能力。

新增设备适配时，建议同时补充以下内容：

1. 在 `miwu-support/src/main/java/miwu/device/` 中声明设备类型和服务能力。
2. 为关键属性选择合适的 Widget，并确认读写权限。
3. 在 `app/mock-devices.yaml` 增加代表型号和能力描述。
4. 运行 Mock 编译与相关测试，确认控件加载、写入和状态回读。

## 反馈新设备

如果你的设备不在表格中，请在 [Issues](https://github.com/sky130/MiWu/issues) 提交：

- 产品名称和完整型号
- 米家中的设备截图
- 需要支持的控制项
- 可复现的问题或错误信息
