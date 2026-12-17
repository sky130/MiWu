package miwu.miot.provider

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import miwu.miot.model.MiotUser
import kotlin.coroutines.CoroutineContext
import miwu.miot.model.login.LoginQrCode

interface MiotLoginProvider {

    /**
     * 账号密码登录
     * @param user 用户名
     * @param pwd 密码
     * @return 登录成功返回 MiotUser，否则返回 null
     */
    suspend fun login(user: String, pwd: String): Result<MiotUser>

    /**
     * 扫码登录（简易版）
     * @param pollUrl 长轮询地址（二维码取码响应中的 lp）
     * @return 登录成功返回 MiotUser，否则返回 null
     */
    suspend fun loginByQrCode(pollUrl: String): Result<MiotUser>

    /**
     * 扫码登录（带回调）
     * @param pollUrl 长轮询地址（二维码取码响应中的 lp）
     * @param onSuccess 登录成功回调
     * @param onTimeout 超时回调
     * @param onFailure 失败回调
     * @param context 回调所用协程上下文，默认 Dispatchers.Default
     */
    suspend fun loginByQrCode(
        pollUrl: String,
        onSuccess: suspend CoroutineScope.(MiotUser) -> Unit,
        onTimeout: suspend CoroutineScope.() -> Unit,
        onFailure: suspend CoroutineScope.(Throwable?) -> Unit,
        context: CoroutineContext = Dispatchers.Default
    )

    /**
     * 生成二维码
     * @return 登录二维码相关信息
     */
    suspend fun generateLoginQrCode(): Result<LoginQrCode>

    /**
     * 刷新serviceToken
     * @param miotUser 用户信息
     * @return 刷新成功返回 [MiotUser]，否则携带错误
     * @see miwu.miot.exception.MiotAuthException
     */
    suspend fun refreshServiceToken(miotUser: MiotUser): Result<MiotUser>

    /**
     * Cancels active login work and clears cookies held by the login transport.
     *
     * Xiaomi's passToken/serviceToken flow does not expose a supported
     * per-device logout endpoint. Signing out therefore invalidates this
     * application's local session; it must not attempt to log the user out of
     * the Xiaomi account globally.
     */
    suspend fun clearSession() = Unit
}
