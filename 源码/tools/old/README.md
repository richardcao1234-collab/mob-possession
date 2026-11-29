# 重建 Minecraft 1.21 系列 JAR

`build.py` 使用 Java 21 编译从上游 `1.0.5` JAR 恢复的 intermediary 命名空间源码。构建以 Fabric Loom 已生成的合并游戏 JAR、对应补丁版本的 Fabric API、Fabric Loader 和 Mixin 为编译依赖。构建产物包含模组类与资源。游戏与依赖 JAR 由启动器提供。

```sh
python3 tools/old/build.py
python3 tools/old/build.py 1.21 1.21.11
python3 tools/old/build.py --mod-version 1.0.5 --output build/recovery-1.21
```

默认将 12 个补丁版本的 `1.0.6` 构建写入 `dist/`。每个 JAR 的 `minecraft` 依赖对应一个补丁版本。

构建会查找 `GRADLE_USER_HOME/caches` 或 `~/.gradle/caches`。

- `fabric-loom/<游戏版本>/mojang_minecraft_info.json` 提供对应版本的 Mojang 库坐标。
- `fabric-loom/minecraftMaven` 或 `essential-loom/minecraftMaven` 提供 `minecraft-merged-intermediary`。
- `modules-2/files-2.1` 提供脚本内固定版本的 Fabric API、Loader、Mixin 和 Mojang 库。可使用 `--cache` 指定已有的 Gradle 缓存。
- `--javac` 可显式指定 JDK 21 的 `javac` 可执行文件。

恢复时，两个 Mixin 经由 `Object` 引用执行转换或模式匹配。末影人瞬移的原始 `boolean` 保留成功 20 tick、失败 5 tick 的冷却结果。
