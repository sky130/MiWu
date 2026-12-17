package miwu.miot.common

val RANDOM_TEMP_CHARS = "0123456789ABCDEF".toCharArray()
val LONG_TEMP_CHARS = "1234567890abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ".toCharArray()

const val MI_HOME_USER_AGENT = "APP/com.xiaomi.mihome APPV/6.0.103 iosPassportSDK/3.9.0 iOS/14.4 miHSTS"
const val MIOT_SID = "xiaomiio"
const val MIOT_SERVER_URL = "https://api.io.mi.com/app/"
const val SPEC_SERVER_URL = "https://miot-spec.org/"
const val SERVICE_LOGIN_URL = "https://account.xiaomi.com/pass/serviceLogin?sid=$MIOT_SID&_json=true"
const val SERVICE_LOGIN_AUTH_URL = "https://account.xiaomi.com/pass/serviceLoginAuth2"
const val QRCODE_GENERATE_URL = "https://account.xiaomi.com/longPolling/loginUrl"
const val QR_LOGIN_WAIT_TIMEOUT_SECONDS = 300
const val QR_LOGIN_WAIT_TIMEOUT_MILLIS = QR_LOGIN_WAIT_TIMEOUT_SECONDS * 1_000L
// 给长轮询 transport 留出比服务端扫码超时更长的余量，避免 socket 超时抢占状态机。
const val LOGIN_LONG_POLL_TIMEOUT_MILLIS = QR_LOGIN_WAIT_TIMEOUT_MILLIS + 30_000L
const val MIOT_DEVICE_ICON_URL_PREFIX = "https://home.mi.com/cgi-op/api/v1/baike/v2/product?model="