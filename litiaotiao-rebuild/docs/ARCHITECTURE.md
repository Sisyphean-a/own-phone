# 还原过程与技术说明

## 1. 安装包结构

原应用 2.2 版安装包（3.2 MB）是腾讯乐固（Legu / StubShell）加固包：

```
classes.dex                    63 KB   —— 只有壳
assets/0OO00l111l1l           784 KB   —— 加密的指令流
assets/o0oooOO0oOo.dat / t86 / tarm / tosversion
lib/arm64-v8a/libshell-super.2019.so   乐固 native 壳
lib/arm64-v8a/libshella-4.2.0.10.so   乐固模板残留（实际不加载）
unknown/tencent_stub
```

Manifest 里 `android:name="MyWrapperProxyApplication"`，真实 Application 是
`hello.litiaotiao.app.LttApp`（写死在 `WrapperProxyApplication.className` 常量里）。

## 2. 脱壳链路

壳的行为是"落盘 + 指令回填"：

1. `MyWrapperProxyApplication.attachBaseContext` → `Util.PrepareSecurefiles()`
   把加密载荷拷到 `files/prodexdir/`
2. `System.loadLibrary("shell-super.2019")`，`onCreate` 里调用 native `Ooo0ooO0oO()`
3. native 把 `assets/0OO00l111l1l` 解出来写到 `files/prodexdir/00O000ll111l_0.dex`
4. **但落盘的 dex 是指令抽取后的骨架**：1,729 个类的全部 8,743 个方法体都是 `nop`
   （方法头、try/catch、行号表、字符串池完整保留）
5. native 在类加载前把真实指令**回填**到该 dex 的 `rw-p` 私有内存映射里

验证：直接读 `/proc/<pid>/mem` 中该映射 → 8,743 / 8,743 个方法体全部是真实 Dalvik 指令。
因此完整取码不需要 frida-server，root 直读进程内存即可。

指令区总字节 697,316 ≈ 加密容器 784,880 − 头部开销，与"只抽取指令"的判定一致。

## 3. 从字节码到工程

```
完整 dex(1,490,728 B)
   └─ jadx 1.5.5 ──→ 944 个 .java（含 androidx 源码）
         └─ 只保留业务包 hello / f2 / g2（50 个文件、6,195 行）
               └─ 机械映射 + 结构性修复 ──→ 本工程
```

944 个文件里 894 个是 androidx / material / MMKV 的**被 R8 裁剪过的残骸**（超类方法被删、
注解被剥），无法编译也不该编译——全部换成真实 Maven 依赖。业务代码真正用到的库符号只有 10 个，
逐个映射即可。

### 混淆库符号映射表

业务代码里的 `import d.d;`、`import w.o;` 这类，是被 R8 重命名过的三方库类。逐个确认后映射如下：

| 混淆符号 | 真实 API | 判定依据 |
|---|---|---|
| `d.d` | `androidx.appcompat.app.AppCompatActivity` | 含 `getDelegate` / `onPostCreate` / `onMenuOpened` / `implements AppCompatCallback` |
| `d.e` / `d.g` | `AppCompatCallback` / `AppCompatDelegate` | 同上 |
| `androidx.appcompat.app.b` | `androidx.appcompat.app.AlertDialog` | `extends m implements DialogInterface`，含 `setTitle` / `onCreate` / `getButton` |
| `androidx.appcompat.app.b.a` | `AlertDialog.Builder` | `setPositiveButton` / `setNegativeButton` / `show()` |
| `AlertController.b` | `AlertController.AlertParams` | 字段 `f118e/f120g/f127n/f131r` = `mTitle/mMessage/mCancelable/mView` |
| `RecyclerView.d` | `RecyclerView.Adapter` | `getItemCount` / `onBindViewHolder` / `onCreateViewHolder` |
| `RecyclerView.z` | `RecyclerView.ViewHolder` | 持有 `itemView`，被 `onBindViewHolder` 收参 |
| `SearchView.m` | `SearchView.OnQueryTextListener` | `setOnQueryTextListener(m)` |
| `w.o` | `androidx.core.app.Person` | 字段 `name/icon/uri/key/isBot/isImportant` + `IconCompat` |
| `w.n` | `androidx.core.app.NotificationManagerCompat` | 内部 `NotificationManager` + `areNotificationsEnabled()` |
| `w.k/l/m` | `NotificationCompat` 内部构建产物 | 仅出现在通知组装代码，已整体重写 |
| `y.d` | `androidx.core.content.res.ResourcesCompat` | `getDrawable(Resources,int,Theme)` / `getColorStateList` / `FontCallback` |
| `n.f` | Kotlin `Intrinsics` 合成类 | `a(String,String)` = 字符串 `+`；`b(int)` = `when` 序号映射 |
| `e0.f/d/g/a/b/e` | `androidx.core.splashscreen.SplashScreen` 内部实现 | 使用 `android.window.SplashScreenView` + `postSplashScreenTheme` |
| `androidx.fragment.app.t0` | R8 合成的空捕获类 | 只被 `((t0) x).getClass()` 使用，纯死代码，已删除 |
| `MMKV.h/g` | `MMKV.mmkvWithID` / `MMKV.initialize` | 按调用形态与返回值判定 |
| `MMKV.d/c/a/b/e/f` | `decodeString` / `decodeBool` / `encode` | 同上 |

### 反编译产物的结构性缺陷及修法

| 缺陷 | 表现 | 修法 |
|---|---|---|
| 裸资源 ID | `getString(2131755164)` | 用原 `public.xml` 反查名字 → `R.string.node_whitelist`（共 321 处） |
| `??` 未定类型 | `?? r3 = new Object(){...}` | 匿名类还原为局部类 `ClickPattern` |
| 匿名类带构造参数 | `new OnClickListener(this){...}` + `{this.fXXX = this;}` | 去掉参数与合成字段，`this.fXXX` → `Outer.this` |
| 死寄存器 | `?? r9 = 0;` 恒为 null | 删除，相关实参改 `null` |
| 不可达语句 | `break; break;` / 死循环缺 `break` | 去重、补 `break` |
| `final` 局部变量多次赋值 | `final boolean zHas` 在 try/catch 各赋一次 | 改用临时变量后转 `final` |
| 静态字段前初始化 | 构造器里 `super()` 不是第一条 | 调整顺序 |
| 内嵌类非静态 | `public class a {}` 被静态上下文实例化 | 加 `static` |
| 通知组装残留 | 大量空 `ArrayList` 与 `NotificationCompat` 展开代码 | 用 `NotificationCompat` 风格重写 `LttService.showForegroundNotification()` |

## 4. 工程化改造

- Manifest：`android:name` → `hello.litiaotiao.app.LttApp`，删除壳组件与 `appComponentFactory`
- 依赖：8 个 Maven 依赖替代 894 个反编译库文件
- 资源：从 739 个文件（含全部三方库资源）精简到 42 个应用自有资源
- 资源 ID：改用 `R.*` 引用，不再依赖原包的数值 ID，因此无需 `--stable-ids`
- 原生库：由 `com.tencent:mmkv` AAR 提供（arm64-v8a / armeabi-v7a / x86 / x86_64 四种 ABI），工程内不再单独携带

## 5. 语义化收尾

还原过程结束后又做了一轮彻底去混淆，覆盖代码和数据三层：

| 层 | 处理 |
|---|---|
| 包/类 | `f2` / `g2` 拆成 `engine`（数据与规则）与 `runtime`（运行时守护）；`LttService` 的 5 个内部任务类拆到 `task` 包并各自独立成类 |
| 成员 | 单字母类、`f2713z` 形式的字段、`d`/`e`/`g`/`h` 内部类全部按职责命名，注释改为中文 |
| 资源 | `res/values/ids.xml` 的 45 个 view id 全部改成 `名词_位置` 形式（如 `qsnswitch_app_setting_a` → `switch_teen_popup`）；`DOCC` / `IGNORE_TYPE_VIEW_CLICKED` / `FEEDBACK_GENERIC` 三个字符串键名改为 `layout_paths` / `ignore_view_clicked` / `volume_mode` |

字符串键名只改资源名，**值保持不变**——规则 JSON 的键（如 `DOCC`）是已落盘的存量数据契约，
改名会让用户既有规则失效。

对照表见 [CLASS-MAP.md](CLASS-MAP.md)。

## 6. 验证

| 层次 | 手段 | 结果 |
|---|---|---|
| 资源层 | `:app:processDebugResources` | 通过 |
| 编译层 | `:app:compileDebugJavaWithJavac` | 0 error |
| 打包层 | `:app:assembleDebug` | 产出约 8.0 MB APK，5 个 dex，4 种 ABI 的 `libmmkv.so` |
| 运行时 | 安装 + 启动 + 无障碍服务启用 | 见下节 |

> 字节级 diff **不适用**：本工程把混淆的库符号换成了真实 API，call target 必然不同。
> 等价性由"每个映射都是 1:1 API 替换 + 运行时行为验证"共同保证。
