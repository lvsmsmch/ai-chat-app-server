package com.lvsmsmch.aichat

import com.lvsmsmch.aichat.analytics.configureProductAnalytics
import org.koin.ktor.ext.inject
import org.koin.ktor.plugin.Koin
import org.koin.logger.SLF4JLogger
import com.lvsmsmch.aichat.db.Db
import com.lvsmsmch.aichat.di.appModule
import com.lvsmsmch.aichat.jobs.BackgroundJobs
import com.lvsmsmch.aichat.db.Tables
import com.lvsmsmch.aichat.utils.*
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.*
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.*
import io.ktor.server.plugins.compression.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.server.plugins.ratelimit.*
import io.ktor.server.websocket.*
import kotlinx.coroutines.*
import java.time.Duration
import kotlin.time.Duration.Companion.minutes

fun main() {
    logger.info("Application started...")
    // Только петлевой адрес: снаружи сервер доступен через nginx по HTTPS, а
    // прямой порт больше никому не нужен — на нём не было ни TLS, ни защиты от
    // подделки X-Forwarded-For
    embeddedServer(Netty, port = 8080, host = "127.0.0.1") {
        logger.info("Server started...")
        module()
        logger.info("Module configured...")
    }.start(wait = true)
}

fun Application.module() {
    install(ContentNegotiation) {
        json()
    }
    // gzip: JSON жмётся в 4-6 раз, крупные списки перестают весить сотни КБ
    install(Compression) { gzip() }
    install(WebSockets) {
        pingPeriod = Duration.ofSeconds(15)
        timeout = Duration.ofSeconds(60)
        maxFrameSize = Long.MAX_VALUE
        masking = false
    }
    install(RateLimit) {
        global {
            rateLimiter(limit = 1000, refillPeriod = 1.minutes)
        }

        register(RateLimitName("ip-based")) {
            // 100/мин не хватало: активная навигация по приложению (профили,
            // лента, лимиты, синки) легко превышала порог и валила экраны в 429
            rateLimiter(limit = 400, refillPeriod = 1.minutes)
            // getUserIp, а не remoteHost: за nginx удалённый адрес у ВСЕХ
            // запросов один и тот же — адрес самого прокси, и всё приложение
            // оказалось бы в общем ведре лимитов. Настоящий адрес приходит
            // в X-Forwarded-For, который nginx проставляет сам
            requestKey { call ->
                call.getUserIp()
            }
        }

        register(RateLimitName("auth-strict")) {
            // 5/мин на IP оказалось слишком узко: за одним адресом сидит целый
            // оператор мобильной связи или офис, и обычные входы соседей друг
            // друга блокировали. Подбор пароля ловится не этим лимитом, а
            // блокировкой по аккаунту (AuthLockoutRepository) и счётчиком
            // попыток у кода, поэтому здесь важнее не мешать живым людям
            rateLimiter(limit = 20, refillPeriod = 1.minutes)
            requestKey { call ->
                call.getUserIp()
            }
        }

        register(RateLimitName("rewarded")) {
            rateLimiter(limit = 3, refillPeriod = 1.minutes)
            requestKey { call ->
                call.request.headers["Authorization"] ?: call.getUserIp()
            }
        }

        register(RateLimitName("ai-search")) {
            rateLimiter(limit = 10, refillPeriod = 1.minutes)
            requestKey { call ->
                call.request.headers["Authorization"] ?: call.getUserIp()
            }
        }
    }

    install(Koin) {
        logger(SLF4JLogger())
        modules(appModule)
    }

    install(CorrelationIdPlugin)
    configureErrorHandling()

    // Postgres: пул, схема (таблицы + индексы создаются, если их ещё нет)
    Db.connect()
    Db.createSchema(Tables.all)
    logger.info("Postgres connected, schema ensured: ${Tables.all.size} tables")

    // Всё остальное собирает Koin: репозитории и сервисы — в di/AppModule.kt,
    // зависимости роутинга — внутри configureRouting()
    val backgroundJobs by inject<BackgroundJobs>()
    backgroundJobs.start()

    // Мёртвые FCM-токены стираются сразу: пуши на них уже никогда не дойдут,
    // а свежий токен приложение пришлёт само при следующем запуске
    val usersRepo by inject<com.lvsmsmch.aichat.user.database.UserRepository>()
    com.lvsmsmch.aichat.utils.FcmSender.onDeadToken = { token ->
        launch { runCatching { usersRepo.clearFcmToken(token) } }
    }

    // Обложки чатов: персонажам без обложки проставляем дефолтную. Разовая
    // операция, повторные старты ничего не меняют — она идемпотентна
    val charactersRepo by inject<com.lvsmsmch.aichat.character.database.CharacterRepository>()
    launch {
        // Раскидки по хэшу здесь БОЛЬШЕ НЕТ: обложки подобраны персонажам по
        // смыслу, и перетасовка на старте затёрла бы этот подбор. Осталось
        // только доставить дефолтную тем, у кого обложки нет вовсе
        // 16.12: «без обоев» — законный выбор, дефолтную обложку больше не
        // доставляем. Старым пустым (null) ставится явная пустая строка
        runCatching { charactersRepo.backfillCovers() }
            .onSuccess { if (it > 0) logger.info("Chat covers normalized to none: $it characters") }
            .onFailure { logger.warn("Cover backfill failed: ${it.message}") }
    }

    configureProductAnalytics()
    configureRouting()

    environment.monitor.subscribe(ApplicationStopping) {
        runBlocking {
            logger.info("Application stopping, cancelling background jobs...")
            backgroundJobs.stop()
        }
    }
}
