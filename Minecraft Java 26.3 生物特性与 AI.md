# Minecraft Java 26.3 生物特性与 AI

核对日期：2026-11-29（台北时间）。Mojang 启动器清单将 **26.3** 标为最新正式版，将 **26.4-pre-2** 标为最新预发布版。以 `minecraft` 命名空间中实现类继承 `net.minecraft.world.entity.Mob` 的注册类型为口径，26.3 有 **90 个**生物 ID，与 26.2 的集合完全一致。26.3 新增了杨木船、杨木运输船和坐垫三类实体。玩家、盔甲架和人体模型属于其他 `LivingEntity`。幼体、毛色、温度外观、驯服状态和多数坐骑组合共享父种 ID；蝌蚪、洞穴蜘蛛、凋灵骷髅等独立注册的变种各自列条。巨人、幻术师等无法常规自然生成的已注册生物仍纳入。 [Mojang 启动器清单][manifest] · [26.3 正式版][release263] · [26.4 Pre-Release 2][pre264]

## 阅读方法

- **生态与特性**记录生成、变种、交互、伤害、物理和状态等与操控相关的原版约束。每种只列控制和测试所需的主要行为。
- **主要 AI**记录自主决策和触发条件。传统 `Goal` 管理目标选择和行为调度，`Brain` 通过传感器、记忆和活动组织行为。额外的 `tick`、伤害处理、碰撞和阶段控制也能产生行为，例如爆炸引信、治愈转换和实体形态变化。
- **属性附录**直接在无模组的 26.3 原版运行时初始化注册表，读取 `EntityType` 和 `DefaultAttributes`。宽高单位为格，生命以点计，2 点等于 1 颗心。移动和飞行字段为底层属性基值。装备、尺寸、幼体、难度、生成时随机化和特性阶段可以修改实例值。攻击基值仅表示属性存在时的默认值，实际触发条件、投射物、爆炸、效果、护甲和免疫另由原版逻辑计算。
- **代码附录**记录每个实体类直接引用的代表性 Goal、AI 模块或生命周期方法，便于在原版类中复核。子类可继承父类的 Goal 或 Brain，表中摘录的直接引用只用于定位。
- 生物 ID 来自原版类，正文名称使用原版简体中文语言资源。个体的体型、伤害和行为仍需在目标版本用实际场景验收。文档描述的是原版行为，模组的实际实现与测试证据应另行记录。

## 90 种生物

| 注册 ID | 原版中文名 | 生态与原版特性 | 主要 AI 与触发条件 |
|---|---|---|---|
| `minecraft:allay` | 悦灵 | 会飞的被动生物，常见于掠夺者前哨站和林地府邸的牢笼。可持有参照物品，跳舞时可用紫水晶碎片使其复制。 | Brain 让它寻找与手持物同类的掉落物，收集后交给赠予者，或送到近期听见并绑定的音符盒。唱片机音乐驱动跳舞状态。 |
| `minecraft:armadillo` | 犰狳 | 热带草原、恶地的被动生物。缩壳时减轻伤害，刷子可取得鳞甲，也会随时间掉落鳞甲。 | Brain 感知疾跑的玩家、骑乘者或亡灵等威胁，停下并缩壳，间歇探头检查，安全后展开。26.3 浸没在液体中时不会主动尝试缩壳。 |
| `minecraft:axolotl` | 美西螈 | 繁茂洞穴水域的水生动物，有体色变种。离水过久会失水，可用水桶携带，热带鱼桶用于繁殖。 | Brain 选择水生猎物和敌对水生生物，受伤后有条件地装死并恢复。协助击杀其交战目标的玩家可获生命恢复并解除挖掘疲劳。 |
| `minecraft:bat` | 蝙蝠 | 昏暗洞穴的被动飞行生物，可倒挂在方块下方。无繁殖和战斗交互。 | 专用服务端 AI 选择空中航点并改向。休息时根据头顶支撑和附近玩家决定继续倒挂或起飞。 |
| `minecraft:bee` | 蜜蜂 | 与蜂巢或蜂箱关联的中立飞行生物。采集花粉能帮助作物生长，蜇人带来的中毒和失刺后死亡属于实体特性。 | Goal 驱动访花授粉、归巢、跟花和护巢。夜间、下雨或带花粉时倾向返巢，受攻击或无保护地采集蜂产品时可能激怒蜂群。 |
| `minecraft:blaze` | 烈焰人 | 下界要塞的敌对飞行生物，免疫火焰，受水和雨伤害，可掉落烈焰棒。 | Goal 锁定玩家，依高度差调整上升，先蓄力再连续发射小火球，随后进入间隔。贴近有效目标时可近战，失去视线时寻路接近。 |
| `minecraft:bogged` | 沼骸 | 沼泽及试炼刷怪笼可见的亡灵骷髅变种。射出剧毒箭，射击间隔较长，可剪下头部蘑菇，暴露于日照会燃烧。 | 继承骷髅的寻敌与弓箭战斗 Goal，使用弓时维持距离、横移和瞄准。中毒来自其特殊箭矢。 |
| `minecraft:breeze` | 旋风人 | 试炼密室的敌对生物。以风弹和弹跳作战，具备偏转多数投射物的规则。风弹产生击退并可触发部分方块。 | Brain 根据目标距离、视线和地形选择重新定位、长跳或向目标发射风弹，以行为状态和冷却约束连续动作。 |
| `minecraft:camel` | 骆驼 | 沙漠村庄的可骑乘动物，可载两名乘客，仙人掌可用于饲喂、繁殖。体型较高，骑乘时可蓄力冲刺越过落差。 | Brain 负责游荡、跟随食物、看向附近实体及坐下、起身等行为。坐姿会影响移动，骑乘冲刺走独立的骑乘控制逻辑。 |
| `minecraft:camel_husk` | 骆驼尸壳 | 沙漠僵尸骆驼，可生成并搭载持矛尸壳和焦骸。日照不燃烧，可用兔子脚疗伤，不能繁殖。 | 继承骆驼的坐姿和骑乘控制。带敌对乘客时跟随其作战，失去敌对乘客后表现为被动。乘客攻击由相应僵尸和骷髅 AI 处理。 |
| `minecraft:cat` | 猫 | 村庄和沼泽小屋可见。可用生鳕鱼或生鲑鱼驯服，有皮毛变种，能威慑苦力怕和幻翼。 | Goal 驱动未驯服时的避人、潜行接近食物、捕猎兔子和幼龟。驯服后可跟随、按命令坐下、在主人床边休息并可能在晨间带礼物。 |
| `minecraft:cave_spider` | 洞穴蜘蛛 | 废弃矿井刷怪笼常见的小型敌对蜘蛛，可攀墙，免疫中毒。普通或困难难度下近战可施加中毒。 | 继承蜘蛛的攀爬导航、近战和扑跃 Goal。主动觅敌受亮度约束，攀墙的实际状态来自水平碰撞。 |
| `minecraft:chicken` | 鸡 | 有温暖、寒冷及温带外观。下落减缓并免受坠落伤害，符合产蛋条件的成年鸡会产蛋，寒冷型产蓝色蛋，温暖型产棕色蛋。 | Goal 驱动用种子引诱、繁殖、受惊逃跑、幼体跟随及漫游。产蛋与缓降分别由实体计时和移动逻辑处理。 |
| `minecraft:cod` | 鳕鱼 | 海洋鱼类，用鳃呼吸，离水会挣扎并窒息。可用水桶转移。 | Goal 驱动避开玩家、随机游动和跟随鱼群领头个体。鱼群归属会影响游动方向，呼吸与离水状态按实体规则更新。 |
| `minecraft:copper_golem` | 铜傀儡 | 铜块配合雕刻南瓜或南瓜灯生成。会氧化，可打蜡或刮除氧化。完全氧化且未上蜡时可变成雕像，铁傀儡可能给它插花。 | Brain 寻找铜箱并取得物品，再把物品放进可接收同类物品的普通箱或陷阱箱。记录已查找的容器，找不到合适的箱子时暂时等待。 |
| `minecraft:cow` | 牛 | 有温暖、寒冷及温带外观。成年牛可用桶挤奶，小麦用于引诱与繁殖，死亡可掉落牛肉和皮革。 | Goal 包括受伤惊跑、趋近手持小麦的玩家、繁殖、幼牛跟随成牛、闲逛和观察。挤奶属于玩家交互。 |
| `minecraft:creaking` | 嘎枝 | 苍白之园中可由激活的嘎枝之心生成。心脏关联个体受击时会提示关联方向，破坏心脏可终止该个体。命令召唤的独立个体没有心脏保护。 | Brain 维护巡游和攻击活动，根据玩家视线冻结或解除移动限制。没人有效直视且满足攻击条件时可接近并近战。戴雕刻南瓜的玩家直视时不会使它冻结。心脏绑定、受击反馈和消失条件各自更新。 |
| `minecraft:creeper` | 苦力怕 | 夜间常见敌对生物，雷击可使其充能。可用打火石点燃，爆炸涉及充能、爆炸半径和生物破坏规则。 | Goal 靠近玩家后停止移动并积累引信，追击时会躲避猫和豹猫。普通自主点火下，失去有效目标或视线可使引信回落。 |
| `minecraft:dolphin` | 海豚 | 海洋中立生物，需要到水面换气，离水太久会干燥受伤。游泳时可给附近符合条件的玩家海豚的恩惠，喂鱼可触发寻宝。 | Goal 驱动上浮呼吸、陪游、跃出水面、玩耍掉落物、避开守卫者以及朝附近宝藏结构导航。受攻击时可反击。 |
| `minecraft:donkey` | 驴 | 可驯服、装鞍和加装箱子的马科动物，能与同类繁殖，也能与马繁殖出骡。 | 马科 Goal 驱动进食、诱导、惊跑、育幼与游荡。初次骑乘触发驯服尝试，受控移动和蓄力跳跃由骑乘输入处理。 |
| `minecraft:drowned` | 溺尸 | 海河中的两栖亡灵，也可由普通僵尸长时间溺水转化。个体可能携带三叉戟、钓鱼竿或鹦鹉螺壳。 | Goal 随昼夜、目标是否在水中和自身位置切换水陆路径。持三叉戟时使用远程投掷，其他战斗情况下使用近战，并保留僵尸类寻敌。 |
| `minecraft:elder_guardian` | 远古守卫者 | 海底神殿的大型守卫者，有尖刺反伤，可定期给附近符合条件的玩家施加挖掘疲劳。离水仍能生存并扑腾。 | 继承 GuardianAttackGoal。看见并锁定适格目标后停止游动、同步激光并蓄力，满足持续视线等条件后伤害目标。挖掘疲劳由单独的服务端逻辑处理。 |
| `minecraft:ender_dragon` | 末影龙 | 末地多部位首领，末影水晶可为其治疗。接触伤害、龙息、方块破坏以及死亡序列与首领实体关联。 | 使用专用阶段控制器处理盘旋、飞向祭坛、栖停、追击和火球扫射。阶段决定移动目标，头尾等部位的碰撞与伤害另行处理。 |
| `minecraft:enderman` | 末影人 | 高大的中立生物，可搬运允许的方块，怕水、会因伤害或环境而传送。26.3 不能传送到基岩，骑乘时可被投射物伤害。 | Goal 基于受攻击或被有效直视锁敌，短暂停留后追击、必要时传送接近，空闲时尝试拾放方块。传送还受落脚位置、碰撞、液体和方块标签约束。 |
| `minecraft:endermite` | 末影螨 | 玩家投掷的末影珍珠落地时有机会生成的小型敌对生物，会随时间消失，命名可使其留存。是末影人的主动攻击目标。 | Goal 用近战追逐玩家，并包含受击反击和地面漫游。寿命是单独的实体计时。 |
| `minecraft:evoker` | 唤魔者 | 林地府邸与袭击中的灾厄村民，会召唤恼鬼及尖牙，死亡掉落不死图腾。 | 施法 Goal 按目标距离、当前恼鬼数量、准备和冷却决定召唤或生成尖牙。可用另一种法术改变羊毛颜色，近身时会避开玩家。 |
| `minecraft:fox` | 狐狸 | 针叶林等地可见，有红狐和雪狐。可叼起物品、吃食物并在睡眠时暴露不同姿态，繁殖出的幼狐可记录信任对象。 | Goal 驱动夜间觅食、潜行后扑击小动物、白天找掩护睡觉、躲避未受信任的玩家，以及在信任者遇袭时护卫。 |
| `minecraft:frog` | 青蛙 | 能在陆地跳跃、水中游动，暖、温、冷变种由蝌蚪成熟时的环境决定。吞食小型岩浆怪可生成对应蛙明灯。 | Brain 分水陆空闲、长跳和产卵等活动，按食物标签与路径选择可捕食目标，用舌头拉拽并吞食。繁殖后会找合适水面产卵。 |
| `minecraft:ghast` | 恶魂 | 下界大型漂浮敌对生物，免疫火焰，火球可被击回。 | 随机飞行 Goal 选择航点并避开碰撞，另有转向和火球攻击 Goal。对可见且在范围内的玩家蓄力，满足条件后发射大火球。 |
| `minecraft:giant` | 巨人 | 只能用命令等方式取得的巨型僵尸外观实体，拥有独立的超大碰撞箱和基础属性。 | 类继承 `Monster`，但没有登记主动追击、近战或漫步 Goal。基础移动物理仍生效。 |
| `minecraft:glow_squid` | 发光鱿鱼 | 在幽暗的地下水体生成。亮纹和发光墨迹是视觉效果，实体不会照亮方块。离水缺氧，受伤时会暂时变暗并喷出发光墨迹。 | 沿用鱿鱼在水中变换游动方向与遇袭逃游的 Goal。喷墨和发光恢复由受伤事件与实体计时驱动。 |
| `minecraft:goat` | 山羊 | 山地动物，有普通与尖叫品种。可挤奶、以小麦繁殖。撞上原版可产角方块时可能掉角，两只角分别记录。 | `GoatAi` 用 Brain 安排觅食、活动、选择落点长跳与蓄力冲撞。冲撞需要合适目标、距离与冲刺路径，蓄力结束后沿既定方向移动。 |
| `minecraft:guardian` | 守卫者 | 海底神殿水生敌对生物，能在陆地扑腾。静止时尖刺伸出，符合条件的近战会触发反伤。 | `GuardianAttackGoal` 锁定玩家、鱿鱼或美西螈等符合条件的目标，停游、保持视线并蓄力，完成后造成伤害。另有游动、返回活动限制区域与注视目标等 Goal。 |
| `minecraft:happy_ghast` | 快乐恶魂 | 干枯恶魂经持续浸水可生成小恶魂并成长。成年后配上挽具可载四人，能牵引部分大型生物或船，健康可随时间恢复。 | 幼体跟随玩家或合适的成年生物并受雪球引诱。成年个体围绕家点飞行，挽具和拴绳影响活动范围。首名乘客控制飞行，背上站人时会停止自主移动。 |
| `minecraft:hoglin` | 疣猪兽 | 下界可繁殖的敌对动物，以绯红菌繁殖。成年攻击有明显击退。在不允许稳定存活的维度会转化为僵尸疣猪兽。 | `HoglinAi` 的 Brain 负责感知目标、攻击、互相示警、评估与猪灵的数量关系及回避诡异菌等驱避源。幼体偏向逃跑。 |
| `minecraft:horse` | 马 | 陆地坐骑，毛色和斑纹可遗传。生命、移速、跳跃强度可因个体而异。可驯服、装鞍及马铠。 | 继承马类 Goal，包含未驯服时驮人乱跑和甩下骑手、觅食、寻偶与幼体跟随。已驯坐骑的行走和蓄力跳由乘骑输入控制。 |
| `minecraft:husk` | 尸壳 | 干旱地带的僵尸变种，日照下不燃烧。原版空手打击可附加饥饿，长时间没入水中会先转为普通僵尸。 | 继承僵尸的寻敌、近战、增援和满足条件时的破门逻辑。饥饿效果与水下转化分别由命中和实体计时处理。 |
| `minecraft:illusioner` | 幻术师 | 默认生存流程中不自然生成，也不列入正式袭击波次。原版攻击包括弓箭、使自己隐形并产生视觉分身，以及使目标失明。 | 施法与远程弓箭均走 Goal。分身由镜像法术与客户端渲染维护，不是数个各自行动的幻术师实体。失明、避让及射击分别有独立条件。 |
| `minecraft:iron_golem` | 铁傀儡 | 可由村庄机制产生，也可用铁块和南瓜建造。受伤显示裂纹，可用铁锭修复。近战可将目标击飞，会偶尔为铜傀儡插花。 | Goal 包括守村、接近攻击目标、回应伤害、巡游、回村和献花。对玩家的敌意与生成来源和村庄关系有关。 |
| `minecraft:llama` | 羊驼 | 可驯、装箱并铺地毯。个体强度决定箱内槽位，骑乘本身不提供直接的方向操控。对威胁可吐唾沫。 | Goal 维护商队跟随、寻偶、亲代关系和远程吐击。可对攻击者还击，并主动把符合条件的野生狼选为远程目标。 |
| `minecraft:magma_cube` | 岩浆怪 | 下界敌对立方生物，免疫火焰和熔岩。体型影响生命、护甲、触碰攻击与跳跃，大个体死亡可分裂。 | 继承立方生物跳跃控制和转向 Goal。锁定目标后缩短跳跃等待并朝其方向跃进，在接触条件满足时造成伤害。 |
| `minecraft:mooshroom` | 哞菇 | 蘑菇岛动物，分红、棕两种。雷击可切换品种，剪蘑菇会把它转成牛。可取奶或蘑菇煲，棕色个体吃花后可给出对应谜之炖菜。 | 沿用牛类的惊逃、觅食跟随与繁殖 Goal。雷击、剪切、碗和牛奶桶处理走独立的实体交互。 |
| `minecraft:mule` | 骡 | 马与驴杂交所得，可驯服、装鞍及装箱。原版骡子不能继续繁殖。 | 沿用马类的驯化、避险和跳跃控制。成为骑手坐骑后按骑乘输入移动，装箱和鞍的状态由实体交互维护。 |
| `minecraft:nautilus` | 鹦鹉螺 | 海洋中立水生坐骑，离水窒息。可用河豚或河豚桶驯服和繁殖。驯后可装鞍、穿专用护甲，给乘客暂停耗氧的效果。 | Brain 管理漫游和目标行为。受挑衅或选中附近河豚时会冲刺攻击。已驯个体以鞍状态决定漫游范围，骑乘跳跃键触发冲刺。 |
| `minecraft:ocelot` | 豹猫 | 丛林野生猫科，可用生鳕鱼或生鲑鱼获得信任和繁殖。信任使它不再畏惧相应的接近行为，不能获得宠物猫的坐下与传送功能。 | Goal 根据是否信任调整逃避玩家，缓慢接近持鱼者。也可伏近并捕食鸡和符合条件的幼年海龟。 |
| `minecraft:panda` | 熊猫 | 丛林竹林动物，性格由基因决定。会坐下吃竹子、翻滚或仰躺。虚弱品种幼年更常打喷嚏，忧心品种在雷雨中会表现出畏缩。 | 独立 Goal 负责觅食、拾取食物、寻偶、翻滚、躺卧和幼年打喷嚏。繁殖需要附近有足够竹子，攻击与反击行为受性格影响。 |
| `minecraft:parched` | 焦骸 | 沙漠中可替代普通骷髅生成，也可骑在骆驼尸壳上。日照下不自然燃烧，免疫虚弱并射出虚弱箭。 | 继承骷髅目标选择与武器 Goal，在持弓时拉弓和远程攻击，射击间隔较普通骷髅长。虚弱效果来自发射物。 |
| `minecraft:parrot` | 鹦鹉 | 丛林鸟类，可用种子驯服。能落在主人肩上、随附近唱片机跳舞并模仿多种生物叫声。曲奇有毒。 | 飞行导航和 Goal 负责落点、跟随主人、靠近其他生物及坐下。落肩转换为玩家肩部数据，模仿和跳舞由邻近事件或实体状态驱动。 |
| `minecraft:phantom` | 幻翼 | 亡灵飞行怪物，与玩家长期未休息及天空间的生成条件有关。白天会燃烧，体型影响碰撞箱与攻击。 | Goal 负责寻找玩家、沿空中锚点盘旋和切换俯冲。俯冲近身攻击时会受到猫威慑，攻击结束后重新爬升盘旋。 |
| `minecraft:pig` | 猪 | 陆生动物，有暖、温带、寒冷外观。可装鞍骑乘并用胡萝卜钓竿引导及加速。遭雷击可转为僵尸猪灵。 | 通用动物 Goal 实现浮水、惊逃、趋近食物、繁殖、幼体跟随和漫步。坐骑转向与加速走物品操控逻辑。 |
| `minecraft:piglin` | 猪灵 | 下界中立或敌对生物。成年可接受金锭交易，披至少一件金质盔甲可使未被激怒的猪灵容忍玩家。不安全维度中会僵尸化。 | `PiglinAi` 的 Brain 依据记忆处理捡拾和欣赏金物、还价、对开容器等操作的仇恨、躲避特定亡灵、与同类协作狩猎及作战。装备决定近战或弩。 |
| `minecraft:piglin_brute` | 猪灵蛮兵 | 堡垒遗迹的成年斧兵，和普通猪灵一样可僵尸化。不接受交易，金质盔甲不会消除其攻击意图。 | `PiglinBruteAi` 以 Brain 维护出生据点、巡逻与近战目标。会追击玩家及部分敌方生物，受伤时可联动其他猪灵。 |
| `minecraft:pillager` | 掠夺者 | 使用弩的灾厄村民，参与巡逻、前哨与袭击。队长旗帜是个体装备状态，攻击依赖其远程武器。 | `RangedCrossbowAttackGoal` 根据距离和视线推进接近、上弦与开火；其他 Goal 处理响应援护、袭击队形、反击及发现玩家、村民等敌对目标。 |
| `minecraft:polar_bear` | 北极熊 | 寒冷地区的中立动物，游泳能力强。幼崽和成体反应不同，自 26.1 起幼崽不再攻击狐狸。 | 成体在幼崽附近加强对玩家的警戒，受攻击会反击，近身前可站立示警。幼崽主要逃跑和跟随亲代，成体可把威胁传递给同伴。 |
| `minecraft:pufferfish` | 河豚 | 温暖水域鱼类，可用桶捕获，离水会受伤。膨胀会改变状态与外形，接触符合条件的实体时可能刺伤并使其中毒。 | 独立的膨胀 Goal 检查附近威胁。发现威胁后分阶段鼓起，威胁离开后逐渐收缩。接触伤害和毒效果由实体碰撞逻辑处理。 |
| `minecraft:rabbit` | 兔子 | 跳跃式陆地动物，毛色与生境相关，可用胡萝卜或蒲公英类食物繁殖。命令可指定具有独立敌对行为的杀手兔变种。 | Goal 包含受惊逃跑、避开捕食者、趋近食物、跳跃漫步与寻找胡萝卜田。杀手兔额外启用主动近战和寻敌 Goal。 |
| `minecraft:ravager` | 劫掠兽 | 高生命的袭击敌对生物，有时载着灾厄村民。近战被盾牌格挡时可能眩晕，恢复时可咆哮和击退周围实体。 | Goal 负责追击玩家、村民及铁傀儡等目标与直接近战。眩晕、咆哮和撞碎特定方块由实体状态机和适用世界规则控制。 |
| `minecraft:salmon` | 鲑鱼 | 河流与冷水环境常见鱼，有小、中、大体型，可用桶捕获。离水后扑腾并持续失去空气。 | 继承群游鱼 Goal，跟随群首、维持队形并避开过近威胁。尺寸改变碰撞箱体量，目标选择仍走同一套群游机制。 |
| `minecraft:sheep` | 绵羊 | 陆地动物，有颜色、年龄与剪毛状态，可用染料变色、用小麦繁殖。被剪后的羊吃草可重新长毛。 | `EatBlockGoal` 管理寻找和吃草动画，完成后恢复羊毛并可促进幼体成长。其余 Goal 处理惊逃、繁殖、趋近小麦和跟随亲代。 |
| `minecraft:shulker` | 潜影贝 | 末地城敌对生物，依附方块表面。关闭外壳提高护甲并可挡箭，命中的追踪弹使目标漂浮。遭特定命中可触发繁殖复制。 | 具有攻击、窥视开壳和防卫 Goal。附着失效或受伤等情况可触发寻找合法附着面并传送，26.3 的传送标签排除了基岩。 |
| `minecraft:silverfish` | 蠹虫 | 小型敌对节肢；藏身于虫蚀石、圆石、石砖等方块，亦见于要塞刷怪笼。虫蚀方块的产出受精准采集等规则影响。 | 近战追击；受伤后的延迟唤醒会检查近处虫蚀方块并放出同类；无目标时会尝试藏入合法方块，受原版方块破坏规则约束。 |
| `minecraft:skeleton` | 骷髅 | 持弓的敌对亡灵；无遮挡日照可燃烧，有头盔时视头盔耐久缓解。寒冷变种与沙漠变种各有独立 ID。 | 装备决定寻敌后使用弓箭射击还是近战；弓箭目标管理距离、视线、侧移及蓄弓；会躲避狼并寻找遮蔽。 |
| `minecraft:skeleton_horse` | 骷髅马 | 亡灵马，不燃烧，在水下不会像普通马那样溺亡；有幼体数据。自然遭遇来自雷暴中的骷髅马陷阱。 | 陷阱状态限时，玩家靠近后触发闪电视觉并生成骷髅骑手及额外坐骑；解除陷阱以后使用马类移动与骑乘，跳跃受原版坐骑控制。 |
| `minecraft:slime` | 史莱姆 | 体型决定生命、移动和接触攻击能力；小体型不产生有效接触伤害。大体型死亡会分裂；沼泽和史莱姆区块的生成条件不同。 | 以跳跃而非步行推进；定向靠近可攻击目标，未交战时也会改变朝向并周期性跳动；黏液怪通过接触施伤。 |
| `minecraft:sniffer` | 嗅探兽 | 和平陆地动物；嗅探兽蛋孵出幼体，成体可挖出火把花种子或瓶子草荚，可用火把花种子繁殖。 | Brain 按场景切换嗅闻、搜索、挖掘、起身和普通闲逛；合法土壤、附近空间、近期挖掘位置与冷却限制挖掘。 |
| `minecraft:snow_golem` | 雪傀儡 | 玩家用雪块和南瓜生成；热环境、雨水和水可导致受伤，经过合法地面时可留下雪层；可剪去南瓜。 | 主动把敌对生物选为目标并投雪球，雪球一般不造成有效伤害但可伤烈焰人；不具备普通近战 AI，雪迹和热伤害由实体环境逻辑处理。 |
| `minecraft:spider` | 蜘蛛 | 可攀爬墙面、穿行蜘蛛网且免疫中毒；时有骷髅骑在其上，部分高难度生成附带永久药水状态。 | 暗处主动索敌，在明亮环境条件下表现为中立，既有目标受原版亮度判断影响；追逐时近战、跳扑并利用贴墙攀爬。 |
| `minecraft:squid` | 鱿鱼 | 水生喷墨生物；被攻击会喷墨，离水后缺氧，墨囊是掉落物。 | 通过原版游动向量和收缩周期活动；受到攻击时向远离攻击者方向游走。缺氧和受伤喷墨均应与寻路控制区分。 |
| `minecraft:stray` | 流浪者 | 寒地骨骼变种，无保护时日照会燃烧；雪粉可使普通骷髅转化为流浪者。弓箭命中施加缓慢。 | 延续骷髅瞄准、侧移、远距离射击及避狼行为；特殊箭矢的效果来自变种自己的箭生成逻辑。 |
| `minecraft:strider` | 炽足兽 | 炽足兽能在熔岩上行走、免受火焰伤害；离开温暖环境会发冷并减速，站在更温暖的同类上可继承温度。可用鞍与诡异菌钓竿骑行。 | 自主移动会偏向熔岩附近，也会被诡异菌引诱并跟随亲本；骑乘用特定物品接管方向和加速，温度与冷态属于实体状态。 |
| `minecraft:sulfur_cube` | 硫方怪 | 硫洞生成。吞入合法方块后切换成带原型属性的物理对象，改变反弹、滑动、浮力、摩擦和抗性；激活的 TNT 与岩浆块各保留原版爆炸或接触伤害规则。大个体可入桶并可死亡分裂，小个体能用黏液球培养。 | 未吞入时会追随拿着可吞物品的玩家，并搜寻附近掉落物；吞入后原版主动 AI 关闭，普通版本可用剪刀取出方块并恢复 AI，已点燃 TNT 有额外限制。 |
| `minecraft:tadpole` | 蝌蚪 | 独立 ID 的水生幼体；离水缺氧，可装桶并用黏液球加快发育，成长时按环境变成一种青蛙。 | 以 Brain 处理游动、受惊等基础行为，发育年龄与转换独立于主动寻路。 |
| `minecraft:trader_llama` | 行商羊驼 | 行商羊驼，继承羊驼的驯服、驮箱、负重与吐唾沫能力；带独立装饰及和流浪商人的绑定关系。 | 与牵引自己的行商及其攻击者互动；能吐唾沫反击，并继承羊驼的商队跟随。跟随行商的消失计时可被已驯服、骑乘等原版条件改变。 |
| `minecraft:tropical_fish` | 热带鱼 | 暖水鱼，颜色、图案、体形是同一 ID 的变体；可装水桶，离水缺氧。 | 采用鱼群跟随目标和群体游动，遇伤害可惊逃。图案、颜色和尺寸数据与目标选择彼此独立。 |
| `minecraft:turtle` | 海龟 | 海龟可水陆两栖，孵化后记住出生海滩；在沙上产卵，幼体成长时掉海龟鳞甲。 | 下蛋前导航回家，选择合法沙块并挖沙产卵；也会寻水、远距离巡游、跟随海草和惊逃。携卵及幼体阶段改变行为。 |
| `minecraft:vex` | 恼鬼 | 小型飞行敌对生物，能穿过方块；唤魔者召唤个体有寿命，逾期周期性损失生命。 | 飞向并突进攻击目标，亦可在绑定范围附近随机移动；可能继承召唤者的攻击目标；冲锋状态驱动视觉。 |
| `minecraft:villager` | 村民 | 有生物群系外观、职业、交易和声望；工作站、床、钟是主要 POI，幼年期没有正常职业交易。 | Brain 以传感器、记忆、活动日程组织工作、会合、休息、躲避、求生、繁殖、存放食物和守卫召唤等；交易操作与 Brain 日程不同，26.3 升级时新增交易立即出现。 |
| `minecraft:vindicator` | 卫道士 | 持斧近战的灾厄村民，林地府邸和袭击可见。特殊命名可触发 `Johnny` 广泛攻击行为。 | 选取玩家、村民等目标后高速贴身攻击；参与袭击推进，特定条件会原版破门；特殊名字扩大可攻击目标。 |
| `minecraft:wandering_trader` | 流浪商人 | 无常驻工作站的流浪交易者，有消失计时和交易表，通常带两只行商羊驼。 | 向远行目标周围移动并躲避敌对生物；可在夜间饮隐身药水、白天饮奶解除。交易与存在计时按原版规则执行。 |
| `minecraft:warden` | 监守者 | 监守者没有普通视觉索敌，感知振动及嗅闻，可追踪怒气；散发黑暗，并具备强近战、隔墙音波和钻地休眠。 | Brain 管理涌现、调查、嗅闻、怒吼、战斗和钻地；振动与嗅觉影响其嫌疑和怒气，战斗时按原版距离、状态和蓄力决定是否释放音波。 |
| `minecraft:witch` | 女巫 | 敌对投掷者，雷击可使村民转变成女巫；具有抗药水伤害的机制，喝药期间减速。 | 视目标距离、生命和已有状态挑选喷溅药水；受伤、燃烧、在水里或接敌时按条件饮相应药水；参与袭击时能为灾厄同伴投有益药水。 |
| `minecraft:wither` | 凋灵 | 三头飞行 Boss，建成后先充能并爆炸；免疫多数状态，半血阶段出现防御状态并能抵挡多数普通弹射物。破坏合法方块、凋零和治疗皆受原版规则控制。 | 主头及两侧头维护有差别的远程目标，通过不同发射时机投掷凋灵之首；生命阶段、充能、悬浮和目标有效性影响行为。 |
| `minecraft:wither_skeleton` | 凋灵骷髅 | 下界要塞高大亡灵，通常持石剑，火焰免疫；近战附加凋零，受充能苦力怕等有效方式击杀可涉及头颅掉落规则。 | 常规原版战斗是持剑近战并主动攻击适用目标；装备更改可切换继承自骷髅系的远程行为。强制弓箭操作属于模组设计。 |
| `minecraft:wolf` | 狼 | 狼有多个外观变种，可驯服、穿狼铠、坐下及繁殖；野狼会猎食并有群体愤怒。幼崽、主人和姿态是状态。 | 有目标时追咬；驯服后可跟随或传送到主人，并针对原版允许的主人受伤来源防卫；26.3 `no_wolf_retaliation` 标签可禁止某些伤害引发反击。 |
| `minecraft:zoglin` | 僵尸疣猪兽 | 疣猪兽在不合适维度滞留后可转换成僵尸疣猪兽；有幼体、亡灵特性和击退攻击。 | Brain 广泛选取目标并追击攻击，目标筛选排除同类及少数特例，例如苦力怕；无目标时闲逛。不同于活疣猪兽，它不以躲避诡异菌为核心行为。 |
| `minecraft:zombie` | 僵尸 | 地面亡灵；日照受头盔及遮蔽影响，长时间淹水可转成溺尸。幼年、捡装备和增援属性都能改变实际战斗。 | 可追击玩家、村民及其它原版目标；难度、个体和游戏规则决定破门和召唤增援时机；寻遮蔽及淹水转换应区分。 |
| `minecraft:zombie_horse` | 僵尸马 | 僵尸马在 1.21.11 起已有自然遭遇，可与持矛僵尸一起出现；可用红蘑菇治疗，亡灵、日照和骑乘规则有别于普通马。 | 可被红蘑菇引诱；有敌对骑手时受骑手驱动，原版主动攻击来自骑手；已互动可持久化。26.1 起受伤时不再执行恐慌行为。 |
| `minecraft:zombie_nautilus` | 僵尸鹦鹉螺 | 水生亡灵，温暖海洋中的珊瑚外观与常规形态共享同一 ID；可驯服、乘骑、装备鹦鹉螺甲，海中会和持三叉戟的溺尸同现，无法繁殖。 | 有敌对骑手时可形成联动战斗，失去骑手后按原版条件表现被动；水中移动、坐骑冲刺及呼吸效应由鹦鹉螺族逻辑控制。 |
| `minecraft:zombie_villager` | 僵尸村民 | 继承亡灵和村民职业/交易数据，可在虚弱作用下使用金苹果治愈；附近特定方块可加速，26.3 将方块集合数据化。 | 未治愈时按僵尸行为追击适用目标；治愈倒计时、转换及职业数据迁移是实体状态，附身应正确处理目标换实体。 |
| `minecraft:zombified_piglin` | 僵尸猪灵 | 僵尸猪灵通常中立，免疫火焰；可具幼年和装备变体，会用金剑，能在下界等环境生成。 | 依据持续愤怒记忆攻击冒犯者并向附近同类扩散仇恨；无目标时闲逛。其状态不同于普通猪灵的金物交易和维度僵尸化。 |

## 原版注册属性与代码定位

类别为游戏内部 `MobCategory`，例如 `misc` 为实体注册分类。该字段与自然生成、敌对行为和可召唤性分别判断。宽高是 `EntityType` 注册尺寸。表中的「—」表示该默认定义中没有对应属性。「实现定位」最多列出三个代表性类或方法，实体类实际拥有的逻辑以字节码与父类为准。

| ID | 类别 | 宽 × 高 | 最大生命 | 护甲 | 攻击 | 移动 | 飞行 | 跟随范围 | 实现定位 |
|---|---|---:|---:|---:|---:|---:|---:|---:|---|
| `allay` | `creature` | 0.35 × 0.6 | 20 | 0 | 2 | 0.1 | 0.1 | 16 | `Allay` · `AllayAi`, `customServerAiStep`, `aiStep` |
| `armadillo` | `creature` | 0.7 × 0.65 | 12 | 0 | — | 0.14 | — | 16 | `Armadillo` · `ArmadilloAi`, `customServerAiStep`, `tick` |
| `axolotl` | `axolotls` | 0.75 × 0.42 | 14 | 0 | 2 | 1 | — | 16 | `Axolotl` · `AxolotlAi`, `customServerAiStep`, `hurtServer` |
| `bat` | `ambient` | 0.5 × 0.9 | 6 | 0 | — | 0.7 | — | 16 | `Bat` · `customServerAiStep`, `tick`, `hurtServer` |
| `bee` | `creature` | 0.55 × 0.5 | 10 | 0 | 2 | 0.3 | 0.6 | 16 | `Bee` · `BeeAttackGoal`, `BeeBecomeAngryTargetGoal`, `BeeEnterHiveGoal` |
| `blaze` | `monster` | 0.6 × 1.8 | 20 | 0 | 6 | 0.23 | — | 48 | `Blaze` · `BlazeAttackGoal`, `NearestAttackableTargetGoal`, `HurtByTargetGoal` |
| `bogged` | `monster` | 0.6 × 1.99 | 16 | 0 | 2 | 0.25 | — | 16 | `Bogged` · `父类 AbstractSkeleton` |
| `breeze` | `monster` | 0.6 × 1.77 | 30 | 0 | 3 | 0.63 | — | 24 | `Breeze` · `BreezeAi`, `customServerAiStep`, `tick` |
| `camel` | `creature` | 1.7 × 2.375 | 32 | 0 | — | 0.09 | — | 16 | `Camel` · `CamelAi`, `registerGoals`, `customServerAiStep` |
| `camel_husk` | `monster` | 1.7 × 2.375 | 32 | 0 | — | 0.09 | — | 16 | `CamelHusk` · `父类 Camel` |
| `cat` | `creature` | 0.6 × 0.7 | 10 | 0 | 3 | 0.3 | — | 16 | `Cat` · `CatRelaxOnOwnerGoal`, `CatTemptGoal`, `CatAvoidEntityGoal` |
| `cave_spider` | `monster` | 0.7 × 0.5 | 12 | 0 | 2 | 0.3 | — | 16 | `CaveSpider` · `父类 Spider` |
| `chicken` | `creature` | 0.4 × 0.7 | 4 | 0 | — | 0.25 | — | 16 | `Chicken` · `TemptGoal`, `BreedGoal`, `FloatGoal` |
| `cod` | `water_ambient` | 0.5 × 0.3 | 3 | 0 | — | 0.7 | — | 16 | `Cod` · `父类 AbstractSchoolingFish` |
| `copper_golem` | `misc` | 0.49 × 0.98 | 12 | 0 | — | 0.2 | — | 16 | `CopperGolem` · `CopperGolemAi`, `customServerAiStep`, `tick` |
| `cow` | `creature` | 0.9 × 1.4 | 10 | 0 | — | 0.2 | — | 16 | `Cow` · `父类 AbstractCow` |
| `creaking` | `monster` | 0.9 × 2.7 | 1 | 0 | 3 | 0.4 | — | 32 | `Creaking` · `CreakingAi`, `customServerAiStep`, `aiStep` |
| `creeper` | `monster` | 0.6 × 1.7 | 20 | 0 | 2 | 0.25 | — | 16 | `Creeper` · `MeleeAttackGoal`, `NearestAttackableTargetGoal`, `AvoidEntityGoal` |
| `dolphin` | `water_creature` | 0.9 × 0.6 | 10 | 0 | 3 | 1.2 | — | 16 | `Dolphin` · `DolphinJumpGoal`, `DolphinSwimToTreasureGoal`, `DolphinSwimWithPlayerGoal` |
| `donkey` | `creature` | 1.3965 × 1.5 | 53 | 0 | — | 0.175 | — | 16 | `Donkey` · `父类 AbstractChestedHorse` |
| `drowned` | `monster` | 0.6 × 1.95 | 20 | 2 | 3 | 0.23 | — | 35 | `Drowned` · `DrownedAttackGoal`, `DrownedTridentAttackGoal`, `DrownedGoToBeachGoal` |
| `elder_guardian` | `monster` | 1.9975 × 1.9975 | 80 | 0 | 8 | 0.3 | — | 16 | `ElderGuardian` · `customServerAiStep` |
| `ender_dragon` | `monster` | 16 × 8 | 200 | 0 | — | 0.7 | — | 16 | `EnderDragon` · `aiStep`, `hurtServer` |
| `enderman` | `monster` | 0.6 × 2.9 | 40 | 0 | 7 | 0.3 | — | 64 | `Enderman` · `EndermanLeaveBlockGoal`, `EndermanLookForPlayerGoal`, `EndermanTakeBlockGoal` |
| `endermite` | `monster` | 0.4 × 0.3 | 8 | 0 | 2 | 0.25 | — | 16 | `Endermite` · `MeleeAttackGoal`, `NearestAttackableTargetGoal`, `ClimbOnTopOfPowderSnowGoal` |
| `evoker` | `monster` | 0.6 × 1.95 | 24 | 0 | 2 | 0.5 | — | 12 | `Evoker` · `EvokerAttackSpellGoal`, `EvokerCastingSpellGoal`, `EvokerSummonSpellGoal` |
| `fox` | `creature` | 0.6 × 0.7 | 10 | 0 | 2 | 0.3 | — | 32 | `Fox` · `FoxMeleeAttackGoal`, `FoxBreedGoal`, `FoxEatBerriesGoal` |
| `frog` | `creature` | 0.5 × 0.5 | 10 | 0 | 10 | 1 | — | 16 | `Frog` · `FrogAi`, `customServerAiStep`, `tick` |
| `ghast` | `monster` | 4 × 4 | 10 | 0 | — | 0.7 | 0.06 | 100 | `Ghast` · `GhastLookGoal`, `GhastShootFireballGoal`, `NearestAttackableTargetGoal` |
| `giant` | `monster` | 3.6 × 12 | 100 | 0 | 50 | 0.5 | — | 16 | `Giant` · `父类 Monster` |
| `glow_squid` | `underground_water_creature` | 0.8 × 0.8 | 10 | 0 | — | 0.7 | — | 16 | `GlowSquid` · `aiStep`, `hurtServer` |
| `goat` | `creature` | 0.9 × 1.3 | 10 | 0 | 2 | 0.2 | — | 16 | `Goat` · `GoatAi`, `customServerAiStep`, `aiStep` |
| `guardian` | `monster` | 0.85 × 0.85 | 30 | 0 | 6 | 0.5 | — | 16 | `Guardian` · `GuardianAttackGoal`, `NearestAttackableTargetGoal`, `LookAtPlayerGoal` |
| `happy_ghast` | `creature` | 4 × 4 | 20 | 0 | — | 0.05 | 0.05 | 16 | `HappyGhast` · `HappyGhastAi`, `HappyGhastFloatGoal`, `TemptGoal` |
| `hoglin` | `monster` | 1.3965 × 1.4 | 40 | 0 | 6 | 0.3 | — | 16 | `Hoglin` · `HoglinAi`, `customServerAiStep`, `aiStep` |
| `horse` | `creature` | 1.3965 × 1.6 | 53 | 0 | — | 0.225 | — | 16 | `Horse` · `父类 AbstractHorse` |
| `husk` | `monster` | 0.6 × 1.95 | 20 | 2 | 3 | 0.23 | — | 35 | `Husk` · `父类 Zombie` |
| `illusioner` | `monster` | 0.6 × 1.95 | 32 | 0 | 2 | 0.5 | — | 18 | `Illusioner` · `IllusionerBlindnessSpellGoal`, `IllusionerMirrorSpellGoal`, `NearestAttackableTargetGoal` |
| `iron_golem` | `misc` | 1.4 × 2.7 | 100 | 0 | 15 | 0.25 | — | 16 | `IronGolem` · `MeleeAttackGoal`, `NearestAttackableTargetGoal`, `DefendVillageTargetGoal` |
| `llama` | `creature` | 0.9 × 1.87 | 53 | 0 | — | 0.175 | — | 16 | `Llama` · `LlamaAttackWolfGoal`, `LlamaFollowCaravanGoal`, `LlamaHurtByTargetGoal` |
| `magma_cube` | `monster` | 0.52 × 0.52 | 20 | 0 | 2 | 0.2 | — | 16 | `MagmaCube` · `CubeMobAttackGoal`, `NearestAttackableTargetGoal` |
| `mooshroom` | `creature` | 0.9 × 1.4 | 10 | 0 | — | 0.2 | — | 16 | `MushroomCow` · `父类 AbstractCow` |
| `mule` | `creature` | 1.3965 × 1.6 | 53 | 0 | — | 0.175 | — | 16 | `Mule` · `父类 AbstractChestedHorse` |
| `nautilus` | `water_creature` | 0.875 × 0.95 | 15 | 0 | 3 | 1 | — | 16 | `Nautilus` · `NautilusAi`, `customServerAiStep` |
| `ocelot` | `creature` | 0.6 × 0.7 | 10 | 0 | 3 | 0.3 | — | 16 | `Ocelot` · `OcelotAttackGoal`, `OcelotTemptGoal`, `OcelotAvoidEntityGoal` |
| `panda` | `creature` | 1.3 × 1.25 | 20 | 0 | 6 | 0.15 | — | 16 | `Panda` · `PandaAttackGoal`, `PandaAvoidGoal`, `PandaBreedGoal` |
| `parched` | `monster` | 0.6 × 1.99 | 16 | 0 | 2 | 0.25 | — | 16 | `Parched` · `父类 AbstractSkeleton` |
| `parrot` | `creature` | 0.5 × 0.9 | 6 | 0 | 3 | 0.2 | 0.4 | 16 | `Parrot` · `ParrotWanderGoal`, `FollowOwnerGoal`, `LandOnOwnersShoulderGoal` |
| `phantom` | `monster` | 0.9 × 0.5 | 20 | 0 | 2 | 0.7 | — | 16 | `Phantom` · `PhantomAttackPlayerTargetGoal`, `PhantomAttackStrategyGoal`, `PhantomSweepAttackGoal` |
| `pig` | `creature` | 0.9 × 0.9 | 10 | 0 | — | 0.25 | — | 16 | `Pig` · `TemptGoal`, `BreedGoal`, `FloatGoal` |
| `piglin` | `monster` | 0.6 × 1.95 | 16 | 0 | 5 | 0.35 | — | 16 | `Piglin` · `PiglinAi`, `customServerAiStep`, `hurtServer` |
| `piglin_brute` | `monster` | 0.6 × 1.95 | 50 | 0 | 7 | 0.35 | — | 12 | `PiglinBrute` · `PiglinBruteAi`, `customServerAiStep`, `hurtServer` |
| `pillager` | `monster` | 0.6 × 1.95 | 24 | 0 | 5 | 0.35 | — | 32 | `Pillager` · `HoldGroundAttackGoal`, `NearestAttackableTargetGoal`, `RangedCrossbowAttackGoal` |
| `polar_bear` | `creature` | 1.4 × 1.4 | 30 | 0 | 6 | 0.25 | — | 20 | `PolarBear` · `PolarBearAttackPlayersGoal`, `PolarBearMeleeAttackGoal`, `PolarBearHurtByTargetGoal` |
| `pufferfish` | `water_ambient` | 0.7 × 0.7 | 3 | 0 | — | 0.7 | — | 16 | `Pufferfish` · `PufferfishPuffGoal`, `registerGoals`, `aiStep` |
| `rabbit` | `creature` | 0.49 × 0.6 | 3 | 0 | 3 | 0.3 | — | 16 | `Rabbit` · `RabbitAvoidEntityGoal`, `RabbitPanicGoal`, `MeleeAttackGoal` |
| `ravager` | `monster` | 1.95 × 2.2 | 100 | 0 | 12 | 0.3 | — | 32 | `Ravager` · `MeleeAttackGoal`, `NearestAttackableTargetGoal`, `FloatGoal` |
| `salmon` | `water_ambient` | 0.7 × 0.4 | 3 | 0 | — | 0.7 | — | 16 | `Salmon` · `父类 AbstractSchoolingFish` |
| `sheep` | `creature` | 0.9 × 1.3 | 8 | 0 | — | 0.23 | — | 16 | `Sheep` · `TemptGoal`, `BreedGoal`, `EatBlockGoal` |
| `shulker` | `monster` | 1 × 1 | 30 | 0 | — | 0.7 | — | 16 | `Shulker` · `ShulkerAttackGoal`, `ShulkerDefenseAttackGoal`, `ShulkerNearestAttackGoal` |
| `silverfish` | `monster` | 0.4 × 0.3 | 8 | 0 | 1 | 0.25 | — | 16 | `Silverfish` · `SilverfishMergeWithStoneGoal`, `SilverfishWakeUpFriendsGoal`, `MeleeAttackGoal` |
| `skeleton` | `monster` | 0.6 × 1.99 | 20 | 0 | 2 | 0.25 | — | 16 | `Skeleton` · `tick` |
| `skeleton_horse` | `creature` | 1.3965 × 1.6 | 15 | 0 | — | 0.2 | — | 16 | `SkeletonHorse` · `SkeletonTrapGoal`, `aiStep` |
| `slime` | `monster` | 0.52 × 0.52 | 20 | 0 | 2 | 0.7 | — | 16 | `Slime` · `CubeMobAttackGoal`, `NearestAttackableTargetGoal` |
| `sniffer` | `creature` | 1.9 × 1.75 | 14 | 0 | — | 0.1 | — | 16 | `Sniffer` · `SnifferAi`, `customServerAiStep`, `tick` |
| `snow_golem` | `misc` | 0.7 × 1.9 | 4 | 0 | — | 0.2 | — | 16 | `SnowGolem` · `NearestAttackableTargetGoal`, `RangedAttackGoal`, `LookAtPlayerGoal` |
| `spider` | `monster` | 1.4 × 0.9 | 16 | 0 | 2 | 0.3 | — | 16 | `Spider` · `SpiderAttackGoal`, `SpiderTargetGoal`, `AvoidEntityGoal` |
| `squid` | `water_creature` | 0.8 × 0.8 | 10 | 0 | — | 0.7 | — | 16 | `Squid` · `SquidFleeGoal`, `SquidRandomMovementGoal`, `registerGoals` |
| `stray` | `monster` | 0.6 × 1.99 | 20 | 0 | 2 | 0.25 | — | 16 | `Stray` · `父类 AbstractSkeleton` |
| `strider` | `creature` | 0.9 × 1.7 | 20 | 0 | — | 0.175 | — | 16 | `Strider` · `StriderGoToLavaGoal`, `TemptGoal`, `BreedGoal` |
| `sulfur_cube` | `monster` | 0.49 × 0.49 | 20 | 0 | — | 0.7 | — | 16 | `SulfurCube` · `SulfurCubeTemptGoal`, `SulfurCubeSearchForItemsGoal`, `customServerAiStep` |
| `tadpole` | `creature` | 0.4 × 0.3 | 6 | 0 | — | 1 | — | 16 | `Tadpole` · `TadpoleAi`, `customServerAiStep`, `aiStep` |
| `trader_llama` | `creature` | 0.9 × 1.87 | 53 | 0 | — | 0.175 | — | 16 | `TraderLlama` · `TraderLlamaDefendWanderingTraderGoal`, `NearestAttackableTargetGoal`, `PanicGoal` |
| `tropical_fish` | `water_ambient` | 0.5 × 0.4 | 3 | 0 | — | 0.7 | — | 16 | `TropicalFish` · `父类 AbstractSchoolingFish` |
| `turtle` | `creature` | 1.2 × 0.4 | 30 | 0 | — | 0.25 | — | 16 | `Turtle` · `TurtleBreedGoal`, `TurtleGoHomeGoal`, `TurtleGoToWaterGoal` |
| `vex` | `monster` | 0.4 × 0.8 | 14 | 0 | 4 | 0.7 | — | 16 | `Vex` · `VexChargeAttackGoal`, `VexCopyOwnerTargetGoal`, `VexRandomMoveGoal` |
| `villager` | `misc` | 0.6 × 1.95 | 20 | 0 | — | 0.5 | — | 16 | `Villager` · `customServerAiStep`, `tick` |
| `vindicator` | `monster` | 0.6 × 1.95 | 24 | 0 | 5 | 0.35 | — | 12 | `Vindicator` · `VindicatorJohnnyAttackGoal`, `VindicatorBreakDoorGoal`, `HoldGroundAttackGoal` |
| `wandering_trader` | `creature` | 0.6 × 1.95 | 20 | 0 | — | 0.7 | — | 16 | `WanderingTrader` · `AvoidEntityGoal`, `FloatGoal`, `InteractGoal` |
| `warden` | `monster` | 0.9 × 2.9 | 500 | 0 | 30 | 0.3 | — | 24 | `Warden` · `WardenAi`, `customServerAiStep`, `tick` |
| `witch` | `monster` | 0.6 × 1.95 | 26 | 0 | 2 | 0.25 | — | 16 | `Witch` · `NearestAttackableWitchTargetGoal`, `RangedAttackGoal`, `FloatGoal` |
| `wither` | `monster` | 0.9 × 3.5 | 300 | 4 | 2 | 0.6 | 0.6 | 40 | `WitherBoss` · `NearestAttackableTargetGoal`, `RangedAttackGoal`, `HurtByTargetGoal` |
| `wither_skeleton` | `monster` | 0.7 × 2.4 | 20 | 0 | 2 | 0.25 | — | 16 | `WitherSkeleton` · `NearestAttackableTargetGoal`, `registerGoals` |
| `wolf` | `creature` | 0.6 × 0.85 | 8 | 0 | 4 | 0.3 | — | 16 | `Wolf` · `WolfAvoidEntityGoal`, `FollowOwnerGoal`, `MeleeAttackGoal` |
| `zoglin` | `monster` | 1.3965 × 1.4 | 40 | 0 | 6 | 0.3 | — | 16 | `Zoglin` · `customServerAiStep`, `aiStep`, `hurtServer` |
| `zombie` | `monster` | 0.6 × 1.95 | 20 | 2 | 3 | 0.23 | — | 35 | `Zombie` · `ZombieAttackGoal`, `ZombieAttackTurtleEggGoal`, `NearestAttackableTargetGoal` |
| `zombie_horse` | `monster` | 1.3965 × 1.6 | 25 | 0 | — | 0.225 | — | 16 | `ZombieHorse` · `TemptGoal`, `FloatGoal` |
| `zombie_nautilus` | `monster` | 0.875 × 0.95 | 15 | 0 | 3 | 1.1 | — | 16 | `ZombieNautilus` · `ZombieNautilusAi`, `customServerAiStep` |
| `zombie_villager` | `monster` | 0.6 × 1.95 | 20 | 2 | 3 | 0.23 | — | 35 | `ZombieVillager` · `tick` |
| `zombified_piglin` | `monster` | 0.6 × 1.95 | 20 | 2 | 5 | 0.23 | — | 35 | `ZombifiedPiglin` · `NearestAttackableTargetGoal`, `ZombieAttackGoal`, `HurtByTargetGoal` |

## 26.3 变更与历史新增生物

| 版本 | 与附身审查有关的增量 | 证据 |
|---|---|---|
| 1.21.4 | 新增嘎枝，心脏绑定、注视判定和实体普通实例要分别处理。 | [1.21.4 正式版][release1214] |
| 1.21.5 | 牛、猪和鸡加入冷暖外观；状态与掉落应跟随实体实例及变种规则。 | [1.21.5 正式版][release1215] |
| 1.21.6 | 新增快乐恶魂，幼年恶魂是同一生物的幼体。原版栖息、乘骑、多人座位和平台状态各有独立逻辑。 | [1.21.6 正式版][release1216] |
| 1.21.9 | 新增铜傀儡，包含铜箱取物、普通箱整理、氧化、打蜡和变成雕像等过程。 | [1.21.9 正式版][release1219] |
| 1.21.11 | 新增鹦鹉螺、僵尸鹦鹉螺、骆驼尸壳、焦骸。已有的僵尸马加入自然生成。 | [1.21.11 正式版][release12111] |
| 26.1 | 更新大量幼体模型，部分碰撞箱随之变化，幼年北极熊停止攻击狐狸。金蒲公英可限制部分个体成长。 | [26.1 正式版][release261] |
| 26.2 | 新增硫方怪。其吞入物、适配的物理原型、TNT 引信、受击反弹、分裂及桶装逻辑应分别验证。 | [26.2 正式版][release262] |
| 26.3 | 生物 ID 无增删。末影人骑乘时会受投射物伤害；末影人和潜影贝不再传送到基岩。犰狳完全浸没时不尝试缩壳；远离玩家时，持久化生物也会停止随机走动或游泳；生物生成、传送、海豚跃水和一些行为条件由标签与环境属性约束。 | [26.3 正式版][release263] |
| 26.4 预发布线 | Frostbite 是可近战施加冻结、也可投掷冰球的僵尸变种，当前单列为预发布观察项。 | [首次公布 Frostbite 的快照][frostbite] · [当前预发布说明][pre264] |

### 原版行为复核场景

| 场景 | 原版应保留的观测点 |
|---|---|
| 陆地、水下、空中和攀墙 | 分别用成年/幼年、可游泳/离水缺氧、飞行/踏地、攀附与固定实体，观测移动和碰撞。适合用僵尸、海豚、鳕鱼、恶魂、蜘蛛、潜影贝。 |
| Goal 与 Brain | 用守卫者、骷髅、铜傀儡、村民、监守者和末影龙覆盖 Goal、Brain、传感器和 Boss 分期。记录原版自主行为在正常世界中的触发，以及受控技能的冷却和结束状态。 |
| 特性与环境 | 验证日照亡灵、水敏感末影人、对水的犰狳姿态、硫方怪吞料后的物理、雪傀儡环境伤害、炽足兽冷暖、末影人与潜影贝传送条件。 |
| 个体变种与转换 | 成年/幼体、装备与骑乘、史莱姆尺寸、骷髅变体、蝌蚪长成青蛙、铜傀儡变为雕像、僵尸村民治愈。换实体与原实体死亡分别观测。 |
| 团队与上下文 | 验证攻击目标、原有骑手、BOSS 部件、主人关系、有害状态、Game Rule 和标签改动；含客户端视角及专用技能的项目以进世界后结果为据。 |

## 可复核来源

1. **版本和代码。** [Mojang 启动器版本清单][manifest] · [26.3 官方版本元数据][metadata263] · [26.3 原版客户端 JAR][jar263]（SHA-1 `e877b6a07acd633fb3bb475002175cec036e7b87`） · [26.2 官方版本元数据][metadata262] · [26.2 客户端 JAR][jar262]（SHA-1 `2dc72797acbc1b63fc16a11c4ac393605f453754`）。用 `javap -classpath <26.3-client.jar> -p -c <类的全名>` 查阅表内的原版定位，例如 `net.minecraft.world.entity.monster.Guardian$GuardianAttackGoal`。运行时数值来源为游戏启动 `Bootstrap.bootStrap()` 后的 `EntityTypes` 注册对象与 `DefaultAttributes.getSupplier()`。
2. **语言、生态与数据。** [26.3 官方简中语言文件][zhcn]（资源索引 34，SHA-1 `f87510f4509890eaf176e0de1430f6bb326a6800`）。原版 JAR 内的 `data/minecraft/worldgen/biome`、`tags/entity_type`、`tags/block`、`tags/item`、`loot_table/entities` 和 `sulfur_cube_archetype` 可复核出没、规则标签、掉落及可吞入物关联的物理原型。生成约束还可由 `SpawnPlacements`、生物实现及环境属性提供。
3. **正式版本说明。** [1.21.4][release1214] · [1.21.5][release1215] · [1.21.6][release1216] · [1.21.9][release1219] · [1.21.11][release12111] · [26.1][release261] · [26.2][release262] · [26.3][release263]。与模组移植有关的运行时变更另见 [Fabric 26.3 发布说明][fabric263]。

[manifest]: https://piston-meta.mojang.com/mc/game/version_manifest_v2.json
[metadata263]: https://piston-meta.mojang.com/v1/packages/daeed026145a189ff7234dcd8ed5b916dc18fa9b/26.3.json
[metadata262]: https://piston-meta.mojang.com/v1/packages/dac648b20a6ee96e94654edc70c44738031e432e/26.2.json
[jar263]: https://piston-data.mojang.com/v1/objects/e877b6a07acd633fb3bb475002175cec036e7b87/client.jar
[jar262]: https://piston-data.mojang.com/v1/objects/2dc72797acbc1b63fc16a11c4ac393605f453754/client.jar
[zhcn]: https://resources.download.minecraft.net/f8/f87510f4509890eaf176e0de1430f6bb326a6800
[release1214]: https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-4
[release1215]: https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-5
[release1216]: https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-6
[release1219]: https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-9
[release12111]: https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-11
[release261]: https://www.minecraft.net/en-us/article/minecraft-java-edition-26-1
[release262]: https://www.minecraft.net/en-us/article/minecraft-java-edition-26-2
[release263]: https://www.minecraft.net/en-us/article/minecraft-java-edition-26-3
[pre264]: https://www.minecraft.net/en-us/article/minecraft-26-4-pre-release-2
[frostbite]: https://www.minecraft.net/en-us/article/minecraft-26-4-snapshot-3
[fabric263]: https://fabricmc.net/2026/09/15/263.html
