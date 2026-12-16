package com.lvsmsmch.aichat.utils.updaters

import com.lvsmsmch.aichat._common.IdGenerator
import com.lvsmsmch.aichat._common.database.EntityType
import com.lvsmsmch.aichat.character.database.CharacterRepository
import com.lvsmsmch.aichat.character.database.localized
import com.lvsmsmch.aichat.chat.database.ChatRepository
import com.lvsmsmch.aichat.chat.database.MessageDbo
import com.lvsmsmch.aichat.chat.database.MessageRepository
import com.lvsmsmch.aichat.chat.database.MessageStatus
import com.lvsmsmch.aichat.chat.network.AiMessageGeneratorUtil
import com.lvsmsmch.aichat.notification.pushStrings
import com.lvsmsmch.aichat.utils.TransactionHelper
import com.lvsmsmch.aichat.user.database.UserRepository
import com.lvsmsmch.aichat.utils.FcmSender
import com.lvsmsmch.aichat.utils.logger
import kotlinx.coroutines.*
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToLong

/**
 * Напоминания «вернись в чат» (20.11). Пишет персонаж из последнего чата один
 * на один: заголовок — его имя, картинка — его ава, тап открывает этот чат.
 *
 * Ступени — через [REENGAGE_STEPS_DAYS] дней после последнего сообщения
 * (1, 3, 7). Дальше молчим до винбэка с подарком ([WINBACK_INACTIVE_DAYS]).
 * Человек снова написал — пауза кончилась, при следующей отсчёт с первой
 * ступени.
 *
 * Время — тот же час суток (UTC), в который он писал последний раз: без
 * часового пояса это лучшая догадка, когда ему удобно. Прогон раз в час.
 *
 * Чтобы не заваливать: между напоминаниями не меньше [MIN_GAP_HOURS] часов,
 * и не в тот же день, что пуш о лимите или винбэк. Пропущенную ступень
 * (сервер был выключен, или человек замолчал до запуска фичи) догоняем
 * один раз — самой поздней из подходящих, без серии подряд.
 *
 * С 16.12 текст пишет сам персонаж: одну короткую реплику по последним
 * сообщениям чата ([AiMessageGeneratorUtil.generateReengageTeaser]). Она
 * уходит текстом пуша и ложится в чат обычным сообщением персонажа — открыл
 * пуш, а разговор уже продолжается. Лимит сообщений юзера и счётчики
 * персонажа она не трогает. Не сгенерировалась — уходит прежний
 * фиксированный текст, в чат ничего не пишется.
 */
val REENGAGE_STEPS_DAYS = listOf(1L, 3L, 7L)

/** Дольше этого молчат — уже забота винбэка, а не напоминаний. */
const val REENGAGE_MAX_INACTIVE_DAYS = 10L
private const val MIN_GAP_HOURS = 44L
private const val OTHER_PUSH_GAP_HOURS = 20L

fun configureReengagePushUpdater(
    databaseScope: CoroutineScope,
    userRepository: UserRepository,
    teaser: ReengageTeaser? = null,
): Job {
    val parentJob = SupervisorJob()
    val updaterScope = CoroutineScope(databaseScope.coroutineContext + parentJob)

    updaterScope.launch {
        while (isActive) {
            try {
                // Начало следующего часа + 3 минуты
                val now = Instant.now()
                val next = now.truncatedTo(ChronoUnit.HOURS).plus(1, ChronoUnit.HOURS).plus(3, ChronoUnit.MINUTES)
                delay(Duration.between(now, next).toMillis().coerceAtLeast(1_000))
                runReengagePushes(userRepository, Instant.now(), teaser)
            } catch (e: CancellationException) {
                logger.debug("Reengage push updater cancelled")
                break
            } catch (e: Exception) {
                logger.error("Error during reengage push run: ${e.message}", e)
                delay(60_000)
            }
        }
    }

    return parentJob
}

private fun parseOrNull(iso: String?): Instant? = iso?.let { runCatching { Instant.parse(it) }.getOrNull() }

private fun hoursSince(iso: String?, now: Instant): Long? =
    parseOrNull(iso)?.let { Duration.between(it, now).toHours() }

/** Всё, что нужно, чтобы персонаж сам написал реплику-напоминание и она легла в чат. */
class ReengageTeaser(
    private val characterRepository: CharacterRepository,
    private val chatRepository: ChatRepository,
    private val messageRepository: MessageRepository,
    private val idGenerator: IdGenerator,
    private val transactionHelper: TransactionHelper,
) {
    /** Реплика персонажа по последним сообщениям чата; null — не вышло. */
    suspend fun write(chat: UserRepository.LastDirectChat, language: String?, daysSilent: Long): String? {
        val character = characterRepository.getCharacter(chat.characterId) ?: return null
        val chatDbo = chatRepository.getChatById(chat.chatId) ?: return null
        val history = messageRepository.getMessagesPaginated(chat.chatId, cursor = null, limit = 40).reversed()
        val lang = language?.takeIf { it.isNotBlank() } ?: "en"
        return AiMessageGeneratorUtil.generateReengageTeaser(
            chatDbo = chatDbo,
            characterDbo = character.localized(lang),
            messagesHistory = history,
            responseLanguage = lang,
            daysSilent = daysSilent,
        )
    }

    /** Кладёт реплику в чат обычным сообщением персонажа, без лимитов и счётчиков. */
    suspend fun save(chat: UserRepository.LastDirectChat, text: String) {
        val message = MessageDbo(
            id = idGenerator.generateId(EntityType.MESSAGE),
            chatId = chat.chatId,
            chatClientId = chat.chatClientId,
            senderId = chat.characterId,
            isSentByUser = false,
            text = text,
            status = MessageStatus.COMPLETED.value,
        )
        transactionHelper.withTransaction { session -> messageRepository.insertMessage(session, message) }
    }
}

internal suspend fun runReengagePushes(
    userRepository: UserRepository,
    now: Instant,
    teaser: ReengageTeaser? = null,
) {
    val candidates = userRepository.findReengageCandidates(
        activeAfterIso = now.minus(REENGAGE_MAX_INACTIVE_DAYS, ChronoUnit.DAYS).toString(),
        activeBeforeIso = now.minus(23, ChronoUnit.HOURS).toString(),
    )
    val hourNow = now.atOffset(ZoneOffset.UTC).hour
    var due = 0
    var sent = 0
    var written = 0
    for (user in candidates) {
        val lastActive = parseOrNull(user.lastActiveAt) ?: continue
        if (lastActive.atOffset(ZoneOffset.UTC).hour != hourNow) continue
        val days = (Duration.between(lastActive, now).toMinutes() / 1440.0).roundToLong()
        val step = REENGAGE_STEPS_DAYS.indexOfLast { it <= days }
        if (step < 0) continue

        // Пуш был ДО последнего сообщения — это старая пауза, считаем заново
        val lastPush = parseOrNull(user.lastReengagePushAt)
        val sentInPause = if (lastPush == null || lastPush.isBefore(lastActive)) 0 else user.stage
        if (step < sentInPause) continue
        if (lastPush != null && !lastPush.isBefore(lastActive) &&
            Duration.between(lastPush, now).toHours() < MIN_GAP_HOURS
        ) continue
        if ((hoursSince(user.lastLimitPushAt, now) ?: Long.MAX_VALUE) < OTHER_PUSH_GAP_HOURS) continue
        if ((hoursSince(user.lastWinbackPushAt, now) ?: Long.MAX_VALUE) < OTHER_PUSH_GAP_HOURS) continue

        val chat = userRepository.findLastDirectChat(user.id) ?: continue
        due++
        val line = teaser?.let {
            runCatching { it.write(chat, user.characterLanguage, days) }
                .onFailure { e -> logger.warn("Reengage teaser for ${user.id} failed: ${e.message}") }
                .getOrNull()
        }
        val ok = FcmSender.send(
            token = user.fcmToken,
            title = chat.characterName,
            body = line ?: pushStrings(user.uiLanguage).reengageBody(step),
            route = "chat:${chat.chatClientId}:${chat.characterId}",
            imageUrl = chat.picUrl,
        )
        if (ok) {
            userRepository.markReengagePushSent(user.id, step + 1)
            sent++
            // В чат — только если пуш ушёл: иначе при мёртвом токене реплики
            // копились бы в чате день за днём без единого уведомления
            if (line != null) {
                runCatching { teaser.save(chat, line) }
                    .onSuccess { written++ }
                    .onFailure { e -> logger.warn("Reengage teaser save for ${user.id} failed: ${e.message}") }
            }
        }
    }
    if (due > 0) logger.info("Reengage pushes: $sent sent of $due due, $written written by characters (${candidates.size} in window)")
}
