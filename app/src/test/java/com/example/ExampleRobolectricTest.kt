package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.bluetooth.WireCodec
import com.example.bluetooth.WirePacket
import com.example.firebase.WaslaIdPolicy
import com.example.firebase.WaslaThemeMode
import com.example.ui.theme.WaslaThemesCatalog
import com.example.ui.theme.colorSchemeForTheme
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read app name from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("وصلة", appName)
  }

  @Test
  fun `wasla theme mode parses all 10 themes and maps color schemes`() {
    assertEquals(10, WaslaThemeMode.entries.size)
    assertEquals(10, WaslaThemesCatalog.size)
    WaslaThemeMode.entries.forEach { mode ->
      assertEquals(mode, WaslaThemeMode.fromRaw(mode.name))
      colorSchemeForTheme(mode)
    }
    assertEquals(WaslaThemeMode.LIGHT, WaslaThemeMode.fromRaw(null))
    assertEquals(WaslaThemeMode.LIGHT, WaslaThemeMode.fromRaw("UNKNOWN"))
  }

  @Test
  fun `wire codec round trips all packet types including Arabic UTF-8`() {
    val packets =
      listOf(
        WirePacket.Hello(senderName = "هاتف أحمد"),
        WirePacket.Message(
          id = "msg-1",
          text = "مرحباً! هذه رسالة عبر البلوتوث فقط 🔵\nسطر جديد",
          imageBase64 = "AAAA",
          timestamp = 1700000000000L,
          replyToId = "msg-0",
          replyToSender = "أحمد",
          replyToText = "أهلاً",
        ),
        WirePacket.Ack(id = "msg-1"),
        WirePacket.Typing(isTyping = true),
        WirePacket.Reaction(id = "msg-1", emoji = "❤️"),
        WirePacket.DeleteMessage(id = "msg-1"),
      )

    val out = ByteArrayOutputStream()
    packets.forEach { WireCodec.writePacket(out, it) }

    val input = ByteArrayInputStream(out.toByteArray())
    val decoded = buildList {
      while (true) {
        val next = WireCodec.readPacket(input) ?: break
        add(next)
      }
    }

    assertEquals(packets, decoded)
    assertNull(WireCodec.readPacket(input))
  }

  @Test
  fun `wasla id 30 day rotation enforces interval and avoids repeats`() {
    val now = 1_750_000_000_000L
    val twentyNineDaysAgo = now - (29L * 24L * 60L * 60L * 1000L)
    val thirtyDaysAgo = now - (30L * 24L * 60L * 60L * 1000L)

    assertFalse(WaslaIdPolicy.isRotationDue(twentyNineDaysAgo, now))
    assertEquals(1, WaslaIdPolicy.daysRemaining(twentyNineDaysAgo, now))

    assertTrue(WaslaIdPolicy.isRotationDue(thirtyDaysAgo, now))
    assertEquals(0, WaslaIdPolicy.daysRemaining(thirtyDaysAgo, now))

    val previous = setOf("WSL-AAAAAA", "WSL-BBBBBB")
    val nextId = WaslaIdPolicy.generateRandomWaslaId(excluding = previous)
    assertTrue(nextId.startsWith("WSL-"))
    assertFalse(nextId in previous)
    assertNotEquals("WSL-AAAAAA", nextId)
  }

  @Test
  fun `bot wasla id always ends with بوت وصلة and builds search tokens`() {
    val id1 = WaslaIdPolicy.formatBotWaslaId("english teacher", fallbackSeed = "معلم")
    assertTrue(id1.endsWith(WaslaIdPolicy.BOT_ID_SUFFIX))
    assertTrue(id1.length in 10..60)

    val id2 = WaslaIdPolicy.formatBotWaslaId("chef-بوت وصلة", fallbackSeed = "طاهي")
    assertTrue(id2.endsWith(WaslaIdPolicy.BOT_ID_SUFFIX))
    assertFalse(id2.contains("بوت وصلة-بوت وصلة"))

    val idBlank = WaslaIdPolicy.formatBotWaslaId("", fallbackSeed = "")
    assertTrue(idBlank.endsWith(WaslaIdPolicy.BOT_ID_SUFFIX))
    assertTrue(idBlank.length in 10..60)

    val botTokens =
      WaslaIdPolicy.buildBotSearchTokens(
        botName = "معلم الإنجليزية",
        botWaslaId = id1,
        category = "تعليم",
        shortBio = "يساعدك في تحسين قواعد المحادثة",
      )
    assertTrue(botTokens.size <= 40)
    assertTrue("بوت وصلة" in botTokens)
    assertTrue("معلم" in botTokens)
    assertTrue("تعليم" in botTokens)
    assertTrue(id1.lowercase() in botTokens)

    val userTokens = WaslaIdPolicy.buildSearchTokens("أحمد العراقي", "WSL-7K9M2P")
    assertTrue("أحمد" in userTokens)
    assertTrue("wsl-7k9m2p" in userTokens)
    assertTrue("7k9m2p" in userTokens)
  }
}
