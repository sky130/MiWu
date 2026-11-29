# 查询设备规格

## 确定 URN

- 已有 `MiotDevice` 时，直接取 `specType`；查现有样例时，先看 `app/mock-devices.yaml` 和同型号的测试数据。
- `model`（如 `bull.light.jld01`）是产品型号；`specType`（如 `urn:miot-spec-v2:device:light:0000A001:bull-jld01:1:0000C802`）是完整规格 URN。设备实例查询和 Mock 需要完整 URN。`@Device("light")` 取 URN 的 `name` 段；`@Bind` 同样使用服务和属性或动作 URN 的 `name` 段。
- 四类 spec-type 目录给出规范类型名称，设备目录中的基础 URN 不能替代具体型号及版本的实例。缺少完整 URN 时先从设备记录或型号目录确认，保留版本与修订，避免根据型号拼接。

## 读取公开规格

从仓库根目录执行，脚本仅发 GET，无需账号、Cookie 或 Token：

```sh
python3 .agents/skills/miwu-develop/scripts/fetch_spec_types.py --kind devices
python3 .agents/skills/miwu-develop/scripts/fetch_spec_types.py --kind instances \
  --model bull.light.jld01
python3 .agents/skills/miwu-develop/scripts/fetch_spec_types.py --kind instance \
  --urn 'urn:miot-spec-v2:device:light:0000A001:bull-jld01:1:0000C802' \
  --output /tmp/miwu-light-spec.json
```

| `--kind` | 路径 | 读取内容 |
| --- | --- | --- |
| `devices`, `services`, `properties`, `actions` | `miot-spec-v2/spec/<kind>` | `SpecType.types`，用于查规范名称和描述 |
| `instances` | `miot-spec-v2/instances?status=all` | 下载型号目录，按 `--model` 精确筛选。核对 `status` 与 `version`，从 `type` 取 URN |
| `instance` | `miot-spec-v2/instance?type=<设备 URN>` | 具体设备的 `services`、属性与动作 |

默认写 JSON 到 stdout，失败写 stderr 并以非零状态退出。`MIWU_SPEC_BASE_URL` 可指向测试镜像，`MIWU_SPEC_TIMEOUT_SECS` 可调超时（默认 20 秒）。真实接口和 DTO 对照 `miot-api` 中 `MiotSpecAttrProvider`、`SpecAtt`、`SpecType`，以及 Retrofit 和 KMP 的 `SpecService`。App 多语言数据走 `miot-spec-v2/instance/v2/multiLanguage?urn=<设备 URN>`，通过 provider 获取。

## 分析实例

1. 按 `services[].iid` 确定 `siid`，属性的 `iid` 是 `piid`，动作的 `iid` 是 `aiid`；同一服务名称可以有多个实例，运行时 ID 不写死在通用组件里。
2. 对属性记录 `access`、`format`、`unit`、`value-list` 或 `value-range`，对动作记录 `in` 和 `out` 引用的属性及顺序。分别判断可读、可写、可通知和可执行能力；遇到规格缺项时只展示有根据的功能。
3. `value-range` 是协议字面量 `[min, max, step]`，保留序列化形状，业务代码用 `SpecProperty.parsedValueRange` 并处理 `null`。三个值是独立约束，现有 `ValueRange` 数据类能直接表达；需要区分单个 ID 或单位时再评估 `@JvmInline value class`，不要只为了缩小对象把原始列表包装起来。
4. 修改类型常量时先查 `miwu.spec.MiotSpec` 的 KSP 输出。`miwu-support` 开启 `miwu.spec.enabled`，`SpecProcessor` 通过 KMP provider 读取四类目录，并使用 `Urn.parseFrom` 生成常量。更新生成器或来源，不手改 `build/`。
