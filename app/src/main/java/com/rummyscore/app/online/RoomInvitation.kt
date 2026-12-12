package com.rummyscore.app.online

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder

data class RoomInvitation(val server: String, val code: String)

fun parseRoomInvitation(value: String): RoomInvitation {
    val uri = URI(value)
    require(uri.scheme == "rummyscore" && uri.host == "join" && uri.fragment == null &&
        uri.userInfo == null && uri.port == -1 && uri.path.isEmpty()) { "Invalid room invitation" }
    val entries = uri.rawQuery.orEmpty().split('&').map {
        val parts = it.split('=', limit = 2)
        require(parts.size == 2) { "Invalid invitation fields" }
        parts[0] to URLDecoder.decode(parts[1], "UTF-8")
    }
    require(entries.size == 2 && entries.map { it.first }.toSet() == setOf("server", "code")) {
        "Invalid invitation fields"
    }
    val fields = entries.toMap()
    val server = fields.getValue("server").trimEnd('/')
    val origin = URI(server)
    require(origin.scheme == "https" && origin.host != null && origin.userInfo == null &&
        origin.path.isEmpty() && origin.query == null && origin.fragment == null) {
        "Invitations require an HTTPS game service"
    }
    val code = fields.getValue("code")
    require(code.matches(Regex("[A-Z2-9]{6}"))) { "Invalid invitation room code" }
    return RoomInvitation(server, code)
}

fun roomInvitationLink(server: String, code: String): String =
    "rummyscore://join?server=${URLEncoder.encode(server,"UTF-8")}&code=$code"
