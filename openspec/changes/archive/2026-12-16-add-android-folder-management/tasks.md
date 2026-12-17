# Tasks

## 1. Android 服务端客户端（`:server`）

- [x] 1.1 在 `live/Payloads.kt` 扩展 `/api/info` 解码（`InfoPayload.capabilities.fsManagement`，可选且缺省视为不支持），并新增 `OpenCodeClient.folderManagementSupported(server)` 对接 `GET /api/info`；通过 `OpenCodeClientDecodingTests` 新增 `true`、`false` 和缺少能力字段三种用例验证，运行 `./gradlew :server:test --tests '*OpenCodeClientDecodingTests*'` 通过。
- [x] 1.2 为 `OpenCodeClient` 新增 `createFolder`、`renameFolder`、`deleteFolder`（含实时实现与惰性 `testValue` 默认值），在 `live/LiveFiles.kt` 对接 `POST /api/fs/mkdir`（`path`）、`POST /api/fs/rename`（`path`、`name`）和 `DELETE /api/fs/delete`（`path`、`recursive=true`），并新增 `OpenCodeClientError.folderManagementUnsupported` 及不带错误标签的 404/405 分类（带标签的 `FileNotFoundError` 仍作为普通失败）；用服务端 wire 测试覆盖方法、查询参数、`{location, data:{path}}` 解码、删除 204、裸 404/405 不支持、带标签 404 失败，运行 `./gradlew :server:test` 通过。
- [x] 1.3 更新 `android/docs/parity/server.md`（`OpenCodeClient+Files.swift` / `live/LiveFiles.kt` 行），记录仅 Android 的文件夹管理端点、能力探测与不安全重试行为；验证该行与已实现路由和测试一致。

## 2. 文件夹浏览器 reducer（`:feature:session`）

- [x] 2.1 在 `feature/session/src/main/res/values/strings.xml` 添加英文 `session_folder_*` 字符串资源，覆盖“新建文件夹”“重命名”、删除确认、校验错误和失败/不支持文案，然后在 `android/` 下运行 `python3 scripts/translate.py all` 和 `python3 scripts/translations.py all`；验证两条命令无报错，且 `git diff` 包含新生成的翻译。
- [x] 2.2 为 `FolderBrowserFeature` 新增 `Management`（`Unknown`/`Supported`/`Unsupported`）和 `FolderDialog`（`Create`/`Rename`/`Delete`，含输入草稿与错误）状态、能力检查与对话框 action、共享的文件夹名校验助手（去首尾空白；拒绝空白、`.`、`..`、`/`、`\`、NUL）以及单飞 `busy` 处理；通过 reducer 测试验证能力 `true`/`false`/探测失败时管控控件且不改变懒加载列表与选择、重复探测被忽略、非法名称不发请求。
- [x] 2.3 实现新建/重命名/删除 effect 及结果处理：成功时关闭对话框、使受影响路径子树的缓存列表失效，并通过现有加载路径刷新当前路由；失败时保持对话框打开并显示本地化错误，在 `isUnsupported` 时标记为不支持，忙碌时忽略重复提交，忽略过期路由的结果更新；用 reducer 测试覆盖新建/重命名/删除成功、校验/冲突/服务端失败、名称未变重命名、取消与确认删除、重复提交、缓存失效和刷新失败，运行 `./gradlew :feature:session:test --tests '*FolderBrowser*' --tests '*NewSessionDraft*'` 通过。

## 3. 文件夹浏览器 UI 与 parity 文档（`:feature:session`）

- [x] 3.1 在 `DraftProjects.kt` 的 `FolderBrowserView` 添加管理控件：当服务端支持管理且当前目录已知时，在标题栏显示“新建文件夹”图标按钮；每个文件夹行添加 48 dp 溢出按钮，打开包含“重命名”和“删除”（破坏性着色）的 `DropdownMenu`；保持行点击打开文件夹与 Select 不变，并提供能指明操作和文件夹的无障碍描述；验证 `./gradlew :feature:session:compileDebugKotlin`（或该模块等价的 debug 编译任务）成功且现有会话测试仍通过。
- [x] 3.2 添加新建/重命名/删除 `OpenCodeAlertDialog`，使用 `OpenCodeTextField`/`AlertTextFields`，删除确认文案指明文件夹名并警告内容将被删除，支持行内校验/错误显示、忙碌时禁用/进度状态以及忙碌期间禁止取消/关闭；验证 `./gradlew :app:assembleDebug` 成功，并在 1280×800 dp 平板横屏尺寸下检查对话框和浏览器布局正常。
- [x] 3.3 更新 `android/docs/parity/session.md` 中 `FolderBrowserFeature.kt` 和 `DraftProjects.kt` 行，记录仅 Android 的文件夹管理、服务端能力门控及配套契约引用；验证两行与实现行为一致，且 `git diff -- android/docs/parity/session.md` 包含更新。

## 4. 集成验证

- [x] 4.1 在 `android/` 下运行 `./gradlew :server:test :feature:session:test`，确认所有单元测试通过，包括新增文件夹管理测试和现有浏览/草稿测试。
- [x] 4.2 在 `android/` 下运行 `scripts/check.sh`（assemble、lint 和全部单元测试），确认成功完成。
- [x] 4.3 确认本次变更仅限 Android 且与契约一致：检查 `git status --short` 没有 `ios/` 修改和意外文件，并确认已实现的路由、查询字段、能力字段名与 `design.md` 及 spec 一致。

## Workflow follow-up

- 在 `anomalyco/opencode` 的配套变更：按 `design.md` 中的契约实现 `fs.mkdir`、`fs.rename`、`fs.delete` 以及 `GET /api/info` 的 `capabilities.fsManagement`，并添加服务端测试；由于在服务端声明该能力前管理入口保持隐藏，本仓库的 Android 客户端可安全先行发布。
- 实现评审与验证完成后归档本 OpenSpec 变更。
