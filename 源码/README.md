# 生物附身 1.0.6 构建说明

本目录保留了上游 1.0.5 的九个原始 JAR，以及根据这些发布件恢复并维护的 Java 代码。伴随每个源码组的 `baseline.json` 记录了原始 JAR 的下载地址、SHA-256 和版本范围。Minecraft 26.3 的源码和构建说明在相邻的 `26.3移植` 目录。[上游发布页](https://github.com/richardcao1234-collab/mob-possession/releases/tag/v1.0.5)

在本目录运行以下命令，构建 17 个 Fabric JAR，覆盖 Minecraft Java 1.21 至 26.3 的所有正式补丁版本。

```sh
python3 tools/build_release.py
```

目标 JAR 和 `SHA256SUMS` 保存在 `dist/`。每个 JAR 的文件名和 Fabric Minecraft 依赖均标明准确游戏版本。在 Fabric 实例的 `mods` 目录选择对应的一份 JAR，配合该游戏版本的 Fabric API 使用。1.21 系列的构建使用 JDK 21，26.x 系列使用 JDK 25。

```sh
python3 tools/build_release.py 1.21.11 26.2
python3 tools/build_release.py --verify-only
```

构建所用的依赖位置分别见 [1.21 系列](tools/old/README.md)、[26.1/26.2 系列](tools/official/README.md) 和 [26.3](../26.3移植/构建说明.md)。仓库中的 Java 代码属于模组，不含 Mojang 游戏的源码或字节码。[上游许可证](https://github.com/richardcao1234-collab/mob-possession/blob/main/LICENSE)

需要重新核对发布件时，运行恢复工具。它会校验上游九个 JAR 的 SHA-256，并保留当前已经恢复的源码目录。

```sh
JAVA_25=/path/to/jdk-25/bin/java python3 tools/recover_release.py --vineflower /path/to/vineflower-1.12.0.jar
```
