# 26.3 生物注册表附身测试

此测试用真实的 26.3 Fabric 专用服务器和通过回环地址连接的 Minecraft 客户端。服务器逐一生成 Mojang 26.3 注册的 90 种生物，调用生产模组的附身、控制和解除接口，检查占用、相机、骑乘、控制方向与玩家状态恢复。按键和网络输入使用同目录上一级的实机冒烟测试验证。

在此目录运行：

```sh
python3 build.py --offline --jar ../../源码/dist/mob-possession-26.3-1.0.6.jar
python3 run.py --jar ../../源码/dist/mob-possession-26.3-1.0.6.jar
```

启动器负责生成隔离存档，并将待测 JAR、测试插件和匹配的 Fabric API 装到临时测试实例。服务端仅在显式设置 `-Dmobpossession.registryProbe=true`、绑定 `127.0.0.1` 且回环客户端以 `RosterVerifier` 加入时运行。结果保存到上一层的 `26.3注册表实测.json`，其中记录每个生物的结果、被测 JAR 的摘要及服务端和客户端日志的位置。
