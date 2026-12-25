package com.gz.xg.interceptor

import com.gz.xg.UserContext
import com.gz.xg.exception.WebException
import com.gz.xg.service.JwtService
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpMethod
import org.springframework.stereotype.Component
import org.springframework.web.servlet.HandlerInterceptor

@Component
class AuthInterceptor(
    private val jwtService: JwtService
) : HandlerInterceptor {

    override fun preHandle(request: HttpServletRequest, response: HttpServletResponse, handler: Any): Boolean {
        if (HttpMethod.OPTIONS.matches(request.method)) {
            return true
        }

        val authHeader = request.getHeader("Authorization")
        val tokenParam = request.getParameter("token") ?: request.getParameter("Authorization")
        val token = when {
            !authHeader.isNullOrBlank() && authHeader.startsWith("Bearer ") -> {
                authHeader.removePrefix("Bearer ").trim()
            }
            !authHeader.isNullOrBlank() -> {
                authHeader.trim()
            }
            !tokenParam.isNullOrBlank() -> {
                tokenParam.removePrefix("Bearer ").trim()
            }
            else -> {
                throw WebException(401, "未登录或token无效")
            }
        }

        if (token.isBlank()) {
            throw WebException(401, "未登录或token无效")
        }

        UserContext.set(jwtService.parseToken(token))
        return true
    }

    override fun afterCompletion(
        request: HttpServletRequest,
        response: HttpServletResponse,
        handler: Any,
        ex: Exception?
    ) {
        UserContext.clear()
    }
}