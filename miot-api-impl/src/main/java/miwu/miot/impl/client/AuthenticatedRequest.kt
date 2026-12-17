package miwu.miot.impl.client

import miwu.miot.exception.MiotAuthException
import retrofit2.HttpException

internal suspend inline fun <T> authenticatedRequest(request: () -> T): T = try {
    request()
} catch (error: HttpException) {
    if (error.code() == 401) throw MiotAuthException.tokenExpired(error)
    throw error
}
