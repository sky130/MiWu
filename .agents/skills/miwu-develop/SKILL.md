---
name: miwu-develop
description: 在 MiWu 项目中查询远端 MIoT spec-type，分析真实设备规格，接入 MiwuDevice、MiwuWidget、MiwuLayout 和 Android Wrapper，或调整设备页、登录和 App 基础架构时使用。适用于本仓库的规格绑定、KSP 注册、Mock 验证和模块协作。
---

# MiWu 开发

先读仓库的 `AGENTS.md`，确认当前分支和已有改动。以当前源码、真实设备规格和同类实现为准。保留项目的模块边界、Kotlin 写法和命名；只有逻辑不易看懂时才加简短中文注释。

## 从规格决定改动

1. 拿到型号或完整 device URN，按 [Spec 查询流程](references/spec-type-workflow.md) 取实例。记录服务与属性或动作的名称、实例 ID、访问权限、格式、枚举或范围。区分云端规格缺失和项目尚未支持。
2. 查 `miwu-support` 中已有的设备、组件和布局。已有绑定可用时复用；单个属性或动作需要新行为时写 `MiwuWidget`；多个组件共享状态、行为或生命周期时写 `miwu.support.MiwuLayout`。设备级能力清单由 `MiwuDevice` 的 `@Widgets` 声明。
3. 依照 [设备与组件接入](references/device-widget-workflow.md) 写支持层，并按需在 `miwu-android` 增加 Wrapper。先核对 [KSP 契约](references/ksp-contracts.md) 中的注册键、构造器和注解限制。
4. 复合控件按 [布局设计](references/layout-design.md) 声明并协调子 Widget。涉及设备页初始化、轮询或销毁时，按 [生命周期与 Wrapper](references/lifecycle-and-wrapper.md) 追踪所有权和状态流向。
5. 涉及客户端、账号、缓存或依赖注入时，读 [App 与模块边界](references/project-architecture.md)，找到已有的 Repository、UseCase 或 Gateway 后再扩展。

## 核对结果

- 设备接入时列出真实 URN、可复用的绑定、需要新增的类与规格未暴露的能力。可用 Mock 验证设备页时补样例，并说明尚未上真机验证的行为。
- 用 JDK 21 运行受影响的任务，例如 `./gradlew :miwu-support:compileKotlin :miwu-android:compileDebugKotlin :app:compileDebugKotlin`。协议或设备协调逻辑补有针对性的测试，命令见 [App 与模块边界](references/project-architecture.md)。
- 按可独立审核的改动分阶段提交。提交主题用小写类型前缀和简洁中文，例如 `feat: 接入窗帘方向控制`；使用 GPG 签名，运行 `bash scripts/check-commit-history.sh <base> HEAD`。生成文件、凭证和本机配置不进入提交。
