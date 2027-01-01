# 2.1.1：旧电视 HTTPS 兼容修复

用户实机照片显示：在《乐土之狱》详情页更新选集时，旧 Android OpenSSL 报 SSLProtocolException / SSL23_GET_SERVER_HELLO 握手失败。此时还未进入 ExoPlayer 解码。当前网络实测网站支持 TLS 1.3，证书链经 Let's Encrypt YR2 / Root YR 连接到 ISRG Root X1；不能据桌面及构建机成功就推断旧电视也能连接。

新增 VodTls 仅作用于影视请求：选集/片目/HLS 文本、海报，以及 ExoPlayer 视频分片统一使用每连接 TLS 工厂。Android 29 以下采用仍支持旧 API 的 Conscrypt Android 2.5.3（上游该标签最低 API 9），新系统沿用平台 TLS；若旧机原生库无法加载，安全回退到启用 TLS 1.2 的平台工厂，不回退 TLS 1.0/SSLv3。应用最低版本仍为 API 19。

不安装全局安全 Provider，不设置全局默认 SSL 工厂，不修改 MainActivity 或直播网络栈。只启用 TLS 1.2/1.3，保持引擎默认现代密码套件和 HttpsURLConnection 默认域名校验。ExoPlayer 2.18.7 的包内 openConnection 钩子以薄适配类调用同一工厂，复用其 Range、重定向、超时与数据读取逻辑；升级 ExoPlayer 时需重新验证此固定版本扩展点。

旧系统可能缺当前链所需公共根，因此仅给旧版影视连接的信任管理器补充实际链上的两张 CA 官方根证书；先尝试系统信任，失败后只尝试这两个公共 CA 的正常完整链验证。官方文件 https://letsencrypt.org/certs/isrgrootx1.pem 的 DER SHA-256 固定为 96BCEC06264976F37460779ACF28C5A7CFE8A3C0AAE11A8FFCEE05C0BDDF08C6。实际另一媒体主机链使用 Sectigo Root R46，官方 https://secure.sectigo.com/products/download/cacert/SectigoPublicServerAuthenticationRootR46.crt 的 DER SHA-256 为 7BB647A62AEEAC88BF257AA522D01FFEA395E0AB45C73F93F65654EC38F25A06，另与当前系统验证成功的链根比较一致。构建资源与运行时均验证指纹。不是信任站点自签证书、不信任所有证书、不关闭域名/时间校验；这些根不写入设备系统证书库。

回归新增本机 TLS 1.2 专用测试服务器：受信任测试证书可正常握手，未知自签证书必须拒绝，证书受信任但域名错误仍必须拒绝；并检查全局工厂、域名校验器和 Provider 顺序未改变。测试 CA/私钥只在 build/tls-test 中生成，不放入 APK。另检查真实 ExoPlayer 连接钩子使用同一工厂，APK 包含四种 ABI 的安全连接原生库与固定公共根证书。

长篇 OpenSSL 底层报错改为短提示，区分握手、证书及证书日期问题。现有片库、原生播放、索引、观看记录与同集备用线策略保持。CI 继续跑实际 Java 目录/清单和少量传输头检查；这些测试不等同于在用户电视上完成握手或播放，最终仍需安装修复版实测。
