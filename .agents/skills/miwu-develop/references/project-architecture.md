# App 与模块边界

| 模块 | 放置内容 |
| --- | --- |
| `miot-api`、`miot-api-common` | 规格、协议响应、错误类型、URN 和共享客户端契约 |
| `miot-api-impl`、`miot-api-kmp-impl` | MIoT 服务请求和认证实现。协议变化同时检查两个实现和共享客户端 |
| `miwu-support` | `MiwuDevice`、`MiwuWidget`、`MiwuLayout`、规格绑定、设备运行时、Mock |
| `miwu-android` | Android Wrapper、ViewBinding、drawable、设备页所需的 Android View |
| `miwu-support-annotation`、`miwu-support-processor`、`miwu-icon-android-processor` | 注解与 KSP 输出的来源 |
| `app` | 页面、用户会话、数据持久化、平台集成与 Koin 装配 |

## App 内部

- `app/src/main/java/com/github/miwu/domain/` 放业务模型、Repository 契约、Gateway 和 UseCase。设备页用 `ResolveDeviceSessionUseCase` 根据设备 DID 和当前账号解析会话，UI 通过 `DeviceViewModel` 获取和呈现状态。
- `data/` 放 Repository 实现、MIoT 客户端适配、Room 和 DataStore。本地账号由 `AccountRepositoryImpl` 与 `MiotUserDataStore` 管理；如果调整退出，跟踪当前账号、家庭设备、收藏及平台入口的状态失效，不把网络假设写入 View。
- `platform/` 放 Android 设备标识、快捷磁贴及崩溃处理。`ui/` 放 Activity、Fragment 和 ViewModel。延续用构造注入和明确的协程所有权，不从设备组件中引用 App 对象。
- Koin 从 `KoinApp` 加载 `AppModule`、`MiotModule`；`AppModule` 包含 `DataModule` 与 `DispatcherModule`。Android 运行时的 `MiotModule` 扫描 `miwu.miot.impl`，KSP 在编译时通过 KMP 获取规格目录。装配实例和依赖放在 `di/`，业务对象只接收自己需要的契约与 dispatcher。

- `AccountRepositoryImpl` 负责打开和关闭账号会话。`LoginState.Success(sessionId)` 区分重新登录与令牌刷新。`AccountSession` 对同一会话并发鉴权失败共享刷新，读取最多重试一次。写入、动作与场景不自动重放。退出落盘失败时保留当前会话并反馈失败。
- `HomeRepositoryImpl` 按账号会话和请求批次发布家庭数据。先展示可用设备，独立加载场景和图标。首次加载失败可尝试其他家庭，手动选择失败保留之前的家庭。

## 协议边界

- `LoginViewModel` 持有扫码状态，页面重建复用已有请求。`LoginUseCase` 只对取码时的连接错误与超时有限重试，区分本地等待超时与服务端明确返回的过期。排查不稳定时区分网络失败、等待扫码、超时或过期及业务码；先读本项目契约和实际响应，不猜测远端接口，也不将登录凭证写入日志或测试样例。需要做退出时核对 `AccountRepository.logout()` 的本地清理路径；没有经过验证的服务端撤销接口时，不将本地退出描述成撤销米家授权。
- `miot-api` 的 `MiotResponseValidation` 统一检查顶层及属性或动作结果的业务码，保留 `MiotBusinessException.code` 和操作上下文。业务错误使用 `Exception` 和现有 `Result` 边界表达，避免抛 `Error`，也避免把取消或传输故障当成同一业务错误。

## 验证与提交

使用 JDK 21。按改动范围组合命令：

```sh
./gradlew :miwu-support:compileKotlin :miwu-android:compileDebugKotlin :app:compileDebugKotlin
./gradlew :miot-api:jvmTest :miot-api-impl:test :miot-api-kmp-impl:jvmTest :miwu-support:test :app:testDebugUnitTest
./gradlew :app:connectedDebugAndroidTest
```

第三条需要设备或模拟器，包含 Android Wrapper 的回归测试。若改动登录、会话、请求解析或业务错误，优先运行两个传输实现以及 App 的相关测试。按可独立验证的功能拆分提交，回看近期标题并使用小写前缀及中文说明；CI 的 `scripts/check-commit-history.sh` 会检查标题首字符和线性历史。用 `git log --show-signature` 核对签名和提交顺序。
