
# SteamWatcherX

[![MiraiForum](https://img.shields.io/badge/Forum-Mirai?style=flat-square&label=Mirai
)](https://mirai.mamoe.net/topic/2831/steamwatcherx-%E8%A7%86%E5%A5%B8%E7%BE%A4%E5%8F%8B%E7%9A%84steam%E7%8A%B6%E6%80%81%E5%B9%B6%E5%B0%86%E7%8A%B6%E6%80%81%E5%8F%98%E6%9B%B4%E5%8F%91%E9%80%81%E5%88%B0%E6%8C%87%E5%AE%9Aqq%E7%BE%A4-steam%E8%A7%86%E5%A5%B8%E5%99%A8?_=1760916893487)

视奸你的群友-SteamWatcherX 是一个 mirai 插件，可以订阅群友的Steam状态并将状态变更发送到指定qq群聊

_仓库正在积极维护更新中，喜欢的话可以点个免费的star⭐支持我_

---

## 功能（Features）

- 可以订阅一个或多个 Steam 用户的状态（例如：上线、离线、游戏中，成就获取）。
- 当状态发生变化时，自动向指定的 QQ 群或 mirai 群聊发送通知。
- 支持仅推送稀有成就（全球解锁率低于 10%）。
- 支持本群 Steam 账号备注，推送显示“备注（Steam 昵称）”。
- 引用 Steam 播报即可设置备注、查看或取消本群订阅。
- 图片中的长昵称、游戏名及成就名会自动省略，通知正文保留完整文字。
- 支持简单配置，易于部署和使用。

---

## 安装（Installation）

1. 前往Release下载插件本体
2. 将插件放入mirai控制台的/plugins文件夹中
3. 重启控制台

## 使用方法（How to Use）

- 确保插件正确加载（查看控制台输出）
- 前往配置文件配置steam api key https://steamcommunity.com/dev/apikey
- 重启控制台
- 在你想要获取通知的群聊中发送 `/sw bind Steam64位ID`（例如 `/sw bind 76561198377324521`）
- 可以通过配置Config来修改部分功能

## 指令（Command）


SteamWatcherX 指令列表: 
```
/sw bind [SteamID] - 绑定 Steam 账号
/sw unbind [SteamID] - 解绑 Steam 账号 (不填ID则解绑所有)
/sw remark <SteamID> [备注] - 设置本群备注 (不填备注则清除)
/sw list - 查看本群所有绑定
/sw help - 显示此帮助信息
```

备注可以包含空格，例如 `/sw remark 76561198377324521 一起种田的朋友`。只有绑定者、群主和管理员可以修改本群已绑定账号的备注；各群的备注互不影响，解绑时一并移除。

### 引用播报管理订阅

在 QQ 群里对机器人发出的 Steam 上线、离线、游戏或成就播报选择「回复」，然后输入下表中的指令。引用会自动定位到对应的 Steam 账号，省去输入 `/sw` 和 SteamID 的步骤。

| 回复内容 | 操作 | 谁可以用 |
| --- | --- | --- |
| `备注 Bcz2` | 将本群备注设为 `Bcz2`，备注可以包含空格 | 绑定者、群主、管理员 |
| `清除备注` | 清空本群备注 | 绑定者、群主、管理员 |
| `取消订阅` | 取消这条播报对应的本群订阅 | 绑定者、群主、管理员 |
| `查看订阅` | 查看 SteamID、绑定人 QQ 和本群备注 | 所有群成员 |

例如，绑定者引用游戏播报并回复 `备注 Bcz2` 后，后续播报会把昵称显示为 `Bcz2（Steam 昵称）`。

![在 QQ 群引用 Steam 播报设置备注，后续播报显示新备注](docs/quote-reply-remark.png)

机器人重启或账号重新绑定后，请引用新发出的播报。需要用 SteamID 操作时，可以使用上面的 `/sw` 指令。

## 配置（Config）

- Steam API Key
apiKey: 
- 状态检查间隔 (毫秒), 修改后需重载插件
interval: 60000
- 是否开启在线状态通知
notifyOnline: false
- 是否开启游戏状态通知
notifyGame: true
- 是否开启成就解锁通知
notifyAchievement: true
- 是否仅推送稀有成就，默认关闭；开启时仅推送全球解锁率低于 10% 的成就，仍受 notifyAchievement 总开关控制
notifyRareAchievementOnly: false

获取不到全球解锁率时，普通模式显示“未知”，不会标记为稀有；仅稀有模式会暂缓当前批次，下一轮重试。

### 图片缓存

头像和成就图标保存在插件数据目录的 `cache/avatars` 下。插件启动时清理一次，之后每 24 小时检查一次，无需配置。首次下载不计入复用次数，之后每次成功读取缓存都会刷新闲置时间。

| 成功复用次数 | 连续闲置多久后清理 |
| --- | --- |
| 0 次 | 7 天 |
| 1 至 4 次 | 30 天 |
| 5 次及以上 | 90 天 |

复用次数在清理时和插件正常关闭时保存到 `.image-hits.properties`。升级前没有使用记录的图片按文件修改时间计算，旧版 Steam 哈希命名的头像和图标也会清理。清理只检查该目录下符合缓存命名规则的图片，不递归处理子目录。

图片下载设置了超时和最多三次尝试。损坏或已清理的图片会在下次需要时重新下载，成就图标下载失败时显示默认奖杯图标，并在日志中记录原因。

## 插件图片

- <img width="451" height="528" alt="image" src="https://github.com/user-attachments/assets/72e8ed23-cf4e-4449-8b57-e7c8542783ed" />


- <img width="381" height="173" alt="image" src="https://github.com/user-attachments/assets/97d52860-4fd2-4343-97fa-900c6aba15f7" />


- <img width="389" height="180" alt="image" src="https://github.com/user-attachments/assets/ec661b11-0197-4ccc-9485-ecfc5db4bf32" />


- <img width="414" height="177" alt="image" src="https://github.com/user-attachments/assets/f003b4da-3665-454c-9cdc-92841d9495f6" />


- <img width="300" height="90" alt="rare-achievement" src="https://github.com/user-attachments/assets/7ffd9d9f-86e9-42e7-835b-b96aa5356b9f" />







