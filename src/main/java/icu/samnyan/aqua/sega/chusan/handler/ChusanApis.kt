package icu.samnyan.aqua.sega.chusan.handler

import ext.*
import icu.samnyan.aqua.sega.allnet.TokenChecker
import icu.samnyan.aqua.sega.chusan.ChusanController
import icu.samnyan.aqua.sega.chusan.ChusanData
import icu.samnyan.aqua.sega.chusan.model.request.UserCMissionResp
import icu.samnyan.aqua.sega.chusan.model.userdata.Chu3UserFavorite
import icu.samnyan.aqua.sega.chusan.model.userdata.Chu3UserItem
import icu.samnyan.aqua.sega.chusan.model.userdata.UserMusicDetail
import icu.samnyan.aqua.sega.general.model.CardStatus
import icu.samnyan.aqua.sega.general.model.UserRecentRating
import java.time.format.DateTimeFormatter

@Suppress("UNCHECKED_CAST")
fun ChusanController.chusanInit() {
    matchingApiInit()
    cmApiInit()
    upsertApiInit()

    // Game music popularity (seems to be removed in lmn+)
    "GetGameRanking" {
        val type = parsing { data["type"]!!.int }

        // Maybe 1 = current and 2 = old
        val lst = if (type == 1) (pop.ranking["chusan"] ?: listOf()).map {
            mapOf("id" to it.musicId, "point" to it.weight)
        } else empty
        mapOf("type" to type, "length" to 0, "gameRankingList" to lst)
    }

    "GetGameCourseLevel" {
        // gameCourseLevelList: [{courseId: int, startDate: date, endDate: date}]
        val opts = TokenChecker.getCurrentSession()?.user?.gameOptions
        val lst = listOf(
            // Unlock Challenge
            mapOf("courseId" to 300004, "startDate" to "2019-01-01 00:00:00", "endDate" to "2077-01-01 11:45:14"),
            mapOf("courseId" to 300009, "startDate" to "2019-01-01 00:00:00", "endDate" to "2077-01-01 11:45:14"),
        ) + (0..14).toList().map {
            // Linked Verse
            val difficulty = (opts?.chusanLvDifficulty ?: 5);
            mapOf(
                "courseId" to 500000
                 + (if (it < 12 && difficulty == 0) 1 else difficulty)
                 + (if (it >= 12) 1 else 0) + (it * 100),
                "startDate" to "2019-01-01 00:00:00",
                "endDate" to "2077-01-01 11:45:14"
            )
        }

        mapOf("length" to lst.size, "gameCourseLevelList" to lst)
    }

    "GetGameUCCondition" {
        val lst = listOf(
            mapOf("unlockChallengeId" to 10001, "length" to 1, "conditionList" to listOf(
                mapOf("type" to 1, "conditionId" to 3020798, "logicalOpe" to 1, "startDate" to "2024-03-08 01:00:00", "endDate" to "2077-01-01 11:45:14")
            )),
            mapOf("unlockChallengeId" to 10002, "length" to 1, "conditionList" to listOf(
                mapOf("type" to 0, "conditionId" to -1, "logicalOpe" to 1, "startDate" to "2024-03-08 01:00:00", "endDate" to "2077-01-01 11:45:14")
            ))
        )
        mapOf("length" to lst.size, "gameUnlockChallengeConditionList" to lst)
    }

    "GetUserUC".paged("userUnlockChallengeList") {
        // unlockChallengeId: int, status: int, clearCourseId: int, conditionType: int
        // score: int, life: int, clearDate: date
        db.userChallenge.findByUser_Card_ExtId(uid)
    }

    // The implementation here isn't preferable, but it's functional
    // Condition checks if the user beat a song from a previous stage and unlocks it if so
    fun getLinkedVerseCampaign(): List<Any> {
        val opts = TokenChecker.getCurrentSession()?.user?.gameOptions
        // No other conditions appear to work properly, so the request for the gates is pretty large. Sorry
        fun getChartConditions(musicId: Int) =
            if (opts != null && opts.chusanLvUnlockAll) {
                listOf( mapOf("type" to 3, "conditionId" to 0, "logicalOpe" to 1, "startDate" to "2024-03-08 01:00:00", "endDate" to "2099-12-31 00:00:00") )
            } else {
                (0..5).toList().map {
                    mapOf("type" to 26, "conditionId" to (musicId * 100) + it, "logicalOpe" to 2, "startDate" to "2024-03-08 01:00:00", "endDate" to "2099-12-31 00:00:00") }}

        return db.gameLinkedVerse.findAll().map {
            val lst = getChartConditions(it.musicId)
            mapOf("linkedVerseId" to it.id + 1, "length" to lst.size, "conditionList" to lst)
        } + // ORIGIN is always left unlocked by default
            listOf(mapOf("linkedVerseId" to 10001, "length" to 1, "conditionList" to listOf(
                mapOf("type" to 3, "conditionId" to 0, "logicalOpe" to 1, "startDate" to "2024-03-08 01:00:00", "endDate" to "2099-12-31 00:00:00")
            )))
    }
    "GetGameLVConditionOpen" {
        val lst = getLinkedVerseCampaign()
        mapOf("length" to lst.size, "gameLinkedVerseConditionOpenList" to lst)
    }
    "GetGameLVConditionUnlock" {
        val lst = getLinkedVerseCampaign()
        mapOf("length" to lst.size, "gameLinkedVerseConditionUnlockList" to lst)
    }

    "GetUserLV" {
        val lst = db.userLinkedVerse.findByUser_Card_ExtId(uid)
        mapOf("length" to lst.size, "userLinkedVerseList" to lst, "userId" to uid)
    }

    "GetUserRecMusic".paged("userRecMusicList") {
        // musicId: int, recMusicList: string
        // musicId cannot be the same with the id in recMusicList
        val u = db.userData.findByCard_ExtId(uid) ?: return@paged empty
        val list = (chusan.recommendedMusic[u.id] ?: ls()).filter { it != 1 }

        if (list.isEmpty()) empty
        else ls(mapOf("musicId" to 1, "recMusicList" to list.joinToString(";") { "$it,1" }))
    }

    "GetUserRecRating".paged("userRecRatingList") {
        // Unimplemented for now
        empty
    }

    // Stub handlers
    "GetGameIdlist" { """{"type":"${data["type"]}","length":"0","gameIdlistList":[]}""" }

    "GetTeamCourseSetting" { """{"userId":"${data["userId"]}","length":"0","nextIndex":"0","teamCourseSettingList":[]}""" }
    "GetTeamCourseRule" { """{"userId":"${data["userId"]}","length":"0","nextIndex":"0","teamCourseRuleList":[]}""" }
    "GetUserCtoCPlay" { """{"userId":"${data["userId"]}","orderBy":"0","count":"0","userCtoCPlayList":[]}""" }
    "GetUserRivalMusic" { """{"userId":"${data["userId"]}","rivalId":"0","length":"0","nextIndex":"0","userRivalMusicList":[]}""" }
    "GetUserRivalData" { """{"userId":"${data["userId"]}","length":"0","userRivalData":[]}""" }
    "GetUserPrintedCard" { """{"userId":"${data["userId"]}","length":0,"nextIndex":-1,"userPrintedCardList":[]}""" }

    // Net battle data
    "GetUserNetBattleData" api@ {
        val u = db.userData.findByCard_ExtId(uid) ?: return@api null
        val misc = db.userMisc.findSingleByUser(u)
        val recent = db.netBattleLog.findTop20ByUserOrderByIdDesc(u)
        mapOf("userId" to uid, "userNetBattleData" to mapOf(
            "recentNBSelectMusicList" to (misc?.recentNbSelect ?: empty),
            "recentNBMusicList" to recent.map { it.toDict(u.userName) },
        ))
    }
    "GetUserNetBattleRankingInfo" { """{"userId":"${data["userId"]}","length":"0","userNetBattleRankingInfoList":{}}""" }

    "GetUserSymbolChatSetting".paged("symbolChatInfoList") {
        fun Int.makeSymbols(order: Int) = (1..5).map {
            mapOf(
                "sceneId" to it,
                "symbolChatId" to this,
                "orderId" to order
            )
        }

        db.userData.findByCard_ExtId(uid)?.card?.aquaUser?.gameOptions?.run {
            listOf(chusanSymbolChat1, chusanSymbolChat2, chusanSymbolChat3, chusanSymbolChat4)
                .flatMapIndexed { i, sym -> sym?.makeSymbols(i) ?: empty }
        } ?: empty
    }

    // User handlers
    "GetUserData" {
        db.userData.findByCard_ExtId(uid)?.let{ u -> mapOf("userId" to uid, "userData" to u) }
    }
    "GetUserOption" {
        val userGameOption = db.userGameOption.findSingleByUser_Card_ExtId(uid) ?: (400 - "User not found")
        mapOf("userId" to uid, "userGameOption" to userGameOption)
    }

    "GetUserMate" {
        db.userMate.findByUser_Card_ExtId(uid).let{ u -> mapOf("userId" to uid, "userMateList" to u) }
    }

    "RollGacha" {
        val (gachaId, times) = parsing { data["gachaId"]!!.int to data["times"]!!.int }
        val lst = db.gameGachaCard.findAllByGachaId(gachaId).shuffled().take(times)
        mapOf("length" to lst.size, "gameGachaCardList" to lst)
    }

    "GetGameGachaCardById" {
        val id = parsing { data["gachaId"]!!.int }
        db.gameGachaCard.findAllByGachaId(id).let {
            mapOf("gachaId" to id, "length" to it.size, "isPickup" to false, "gameGachaCardList" to it,
                "emissionList" to empty, "afterCalcList" to empty
            )
        }
    }

    // Introduced in LMN, removed in LMN+
    "GetUserCMission" {
        parsing { UserCMissionResp().apply {
            missionId = parsing { data["missionId"]!!.int }
        } }.apply {
            db.userCMission.findByUser_Card_ExtIdAndMissionId(uid, missionId)?.let {
                point = it.point
                userCMissionProgressList = db.userCMissionProgress.findByUser_Card_ExtIdAndMissionId(uid, missionId)
            }
        }
    }

    // Introduced in LMN+
    "GetUserCMissionList" api@ {
        val missions = parsing { (data["userCMissionList"] as List<JDict>).map { it["missionId"]!!.int } }
        val u = db.userData.findByCard_ExtId(uid) ?: return@api null

        db.userCMission.findByUserAndMissionIdIn(u, missions).map {
            UserCMissionResp().apply {
                missionId = it.missionId
                point = it.point
                userCMissionProgressList = db.userCMissionProgress.findByUserAndMissionId(u, it.missionId)
            }
        }.let { mapOf("userId" to uid, "userCMissionList" to it) }
    }

    // Paged user list endpoints
    "GetUserCardPrintError".paged("userCardPrintErrorList") { db.userCardPrintState.findByUser_Card_ExtIdAndHasCompleted(uid, false) }
    "GetUserCharacter".paged("userCharacterList") { db.userCharacter.findByUser_Card_ExtId(uid) }
    "GetUserCourse".paged("userCourseList") { db.userCourse.findByUser_Card_ExtId(uid) }
    "GetUserCharge".paged("userChargeList") { db.userCharge.findByUser_Card_ExtId(uid) }
    "GetUserDuel".paged("userDuelList") { db.userDuel.findByUser_Card_ExtId(uid) }
    "GetUserGacha".paged("userGachaList") { db.userGacha.findByUser_Card_ExtId(uid) }

    // Paged user list endpoints that has a kind in their request
    "GetUserActivity".pagedWithKind("userActivityList") {
        val kind = parsing { data["kind"]!!.int }
        mapOf("kind" to kind) grabs {
            db.userActivity.findAllByUser_Card_ExtIdAndKind(uid, kind).sortedBy { -it.sortNumber }
        }
    }

    // Check dev/chusan_dev_notes for more item information
    val penguins = ls(8000, 8010, 8020, 8030)

    "GetUserItem".pagedWithKind("userItemList") {
        val rawIndex = data["nextIndex"]!!.long
        val kind = parsing { (rawIndex / 10000000000L).int }
        data["nextIndex"] = rawIndex % 10000000000L
        mapOf("itemKind" to kind) grabs {
            // TODO: All unlock
            val items = db.userItem.findAllByUser_Card_ExtIdAndItemKind(uid, kind).mut

            // Check game options
            db.userData.findByCard_ExtId(uid)?.card?.aquaUser?.gameOptions?.let {
                if (it.chusanInfinitePenguins && kind == 5) {
                    items.removeAll { it.itemId in penguins }
                    items.addAll(penguins.map { Chu3UserItem(kind, it, 999, true) })
                }

                if (it.chusanUnlock29672999Ultima && kind == 12) {
                    val existing = items.map { item -> item.itemId }.toHashSet()
                    setOf(2967, 2999)
                        .filterNot { id -> id in existing }
                        .mapTo(items) { id -> Chu3UserItem(kind, id, 1, true) }
                }
            }

            items
        } postProcess {
            val ni = it["nextIndex"]!!.long
            if (ni != -1L) it["nextIndex"] = ni + (kind * 10000000000L)
        }
    }

    "GetUserFavoriteItem".pagedWithKind("userFavoriteItemList") {
        val kind = parsing { data["kind"]!!.int }
        mapOf("kind" to kind) grabs {
            when (kind) {
                1 -> db.userMisc.findSingleByUser_Card_ExtId(uid)?.favMusic ?: empty
                3 -> db.userFavorite.findAllByUser_Card_ExtIdAndFavTypeAndItemKindOrderByIdAsc(uid, Chu3UserFavorite.FAV_TYPE_ITEM, 3).map { it.itemId }
                else -> empty
            }.mapIndexed { i, id -> mapOf("orderId" to i, "id" to id) }
        }
    }
    "GetUserFavoriteCollection" {
        val kind = parsing { data["itemKind"]!!.int }
        val lst = if (kind in setOf(1, 3, 8, 9, 13)) {
            db.userFavorite.findAllByUser_Card_ExtIdAndFavTypeAndItemKindOrderByIdAsc(uid, Chu3UserFavorite.FAV_TYPE_COLLECTION, kind)
                .mapIndexed { i, fav -> mapOf("orderId" to i, "id" to fav.itemId) }
        } else empty
        mapOf("userId" to uid, "itemKind" to kind, "length" to lst.size, "userFavoriteItemList" to lst)
    }

    val userPreviewKeys = ("userName,reincarnationNum,level,exp,playerRating,lastGameId,lastRomVersion," +
        "lastDataVersion,trophyId,classEmblemMedal,classEmblemBase,battleRankId").split(',').toSet()

    "GetUserPreview" api@ {
        val user = db.userData.findByCard_ExtId(uid) ?: return@api null
        val chara = db.userCharacter.findByUserAndCharacterId(user, user.characterId)
        val option = db.userGameOption.findSingleByUser(user)
        val userDict = user.toJson().jsonMap().filterKeys { it in userPreviewKeys }

        val res = mutableMapOf(
            "userId" to uid, "isLogin" to false, "emoneyBrandId" to 0,
            "lastLoginDate" to user.lastLoginDate, "lastPlayDate" to user.lastPlayDate,
            "userCharacter" to chara,
            "playerLevel" to option?.playerLevel,
            "rating" to option?.rating,
            "headphone" to option?.headphone,
            "chargeState" to 1, "userNameEx" to "", "banState" to user.banState,
        ) + userDict

        if (user.card?.status == CardStatus.MIGRATED_TO_MINATO) {
            res["userName"] = "${res["userName"]}＠ＡｑｕａＤＸ"
        }

        res
    }

    "GetUserMusic".paged("userMusicList") {
        // Compatibility: Older chusan uses boolean for isSuccess
        fun checkAncient(d: List<UserMusicDetail>) = data["version"]?.double?.let { ver ->
            if (ver >= 2.15) d else d.map { entry ->
                entry.toJson().jsonMap().mut.also { it["isSuccess"] = it["isSuccess"].truthy }
            }
        } ?: d

        db.userMusicDetail.findByUser_Card_ExtId(uid).groupBy { it.musicId }
            .mapValues { mapOf("length" to it.value.size, "userMusicDetailList" to checkAncient(it.value)) }
            .values.toList()
    }

    "GetUserLoginBonus".paged("userLoginBonusList") {
        if (!props.loginBonusEnable) empty else db.userLoginBonus.findAllLoginBonus(uid.int, 1, 0)
    }

    "GetUserRecentRating".paged("userRecentRatingList") {
        db.userGeneralData.findByUser_Card_ExtIdAndPropertyKey(uid, "recent_rating_list")
            ?.propertyValue?.some
            ?.split(',')?.dropLastWhile { it.isEmpty() }?.map { it.split(':') }
            ?.map { (musicId, level, score) -> UserRecentRating(musicId.int, level.int, "2000001", score.int) }
            ?: listOf()
    }

    "GetUserMapArea" {
        val maps = parsing { data["mapAreaIdList"] as List<Map<String, String>> }
            .mapNotNull { it["mapAreaId"]?.toIntOrNull() }

        mapOf("userId" to uid, "userMapAreaList" to db.userMap.findAllByUserCardExtIdAndMapAreaIdIn(uid, maps))
    }

    "GetUserTeam" {
        val playDate = parsing { data["playDate"] as String }
        val team = db.userData.findByCard_ExtId(uid)?.card?.aquaUser?.gameOptions?.chusanTeamName?.some
            ?: props.teamName?.some

        if (team.isNullOrEmpty())
            mapOf("userId" to uid, "teamId" to 0)
        else
            // TODO: true team implementation
            mapOf(
                "userId" to uid, "teamId" to 1, "teamRank" to 1, "teamName" to team,
                "userTeamPoint" to mapOf("userId" to uid, "teamId" to 1, "orderId" to 1, "teamPoint" to 1, "aggrDate" to playDate)
            )
    }

    "GetUserRegion" {
        db.userRegions.findByUser_Card_ExtId(uid)
            .map { mapOf("regionId" to it.regionId, "playCount" to it.playCount) }
            .let { mapOf("userId" to uid, "userRegionList" to it) }
    }

    // Game settings
    "GetGameSetting" {
        val version = data["version"].toString()

        // Fixed reboot time triggers chusan maintenance lockout, so let's try minime method which sets it dynamically
        // Special thanks to skogaby
        // Hardcode so that the reboot time always started 3 hours ago and ended 2 hours ago
        val fmt = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
        val now = jstNow()

        // Set the matching & reflector to the one set in the game options, or the external matching server
        val opts = TokenChecker.getCurrentSession()?.user?.gameOptions
        val matching = opts?.chusanMatchingServer?.some ?:
            props.externalMatching?.some ?:
            (req.getHeader("wrapper original url") ?: req.requestURL.toString())
                .removeSuffix("GetGameSettingApi").removeSuffix("ChuniServlet/")
        val reflector = opts?.chusanMatchingReflector?.some ?:
            props.reflectorUrl

        mapOf(
            "gameSetting" to mapOf(
                "romVersion" to "$version.00",
                "dataVersion" to (versionHelper.get(data["clientId"].toString()) ?: "$version.00"),
                "isMaintenance" to false,
                "requestInterval" to 0,
                "rebootStartTime" to now.minusHours(4).format(fmt),
                "rebootEndTime" to now.minusHours(3).format(fmt),
                "isBackgroundDistribute" to false,
                "maxCountCharacter" to 300,
                "maxCountItem" to 300,
                "maxCountMusic" to 300,
                "matchStartTime" to now.withHour(0).withMinute(1).withSecond(0).format(fmt),
                "matchEndTime" to now.withHour(23).withMinute(59).withSecond(0).format(fmt),
                "matchTimeLimit" to 10,
                "matchErrorLimit" to 10,
                "matchingUri" to matching.ensureEndingSlash(),
                "matchingUriX" to matching.ensureEndingSlash(),
                "udpHolePunchUri" to reflector?.ensureEndingSlash(),
                "reflectorUri" to reflector?.ensureEndingSlash(),
            ),
            "isDumpUpload" to false,
            "isAou" to false
        )
    }

    // Static
    "GetGameEvent" static { db.gameEvent.findAll().let { mapOf("type" to 1, "length" to it.size, "gameEventList" to it) } }
    "GetGameCharge" static { db.gameCharge.findAll().let { mapOf("length" to it.size, "gameChargeList" to it) } }
    "GetGameGacha" static { db.gameGacha.findAll().let { mapOf("length" to it.size, "gameGachaList" to it, "registIdList" to empty) } }
    "GetGameMapAreaCondition" static { ChusanData.mapAreaCondition }

    // TODO: Test login bonus
    "GameLogin" {
//        fun process() {
//            val u = db.userData.findByCard_ExtId(uid) ?: return
//            db.userData.save(u.apply { lastLoginDate = LocalDateTime.now() })
//
//            if (!props.loginBonusEnable) return
//            val bonusList = db.gameLoginBonusPresets.findLoginBonusPresets(1, 1)
//
//            bonusList.forEach { preset ->
//                // Check if a user already has some progress and if not, add the login bonus entry
//                val bonus = db.userLoginBonus.findLoginBonus(uid.int, 1, preset.id)
//                    ?: UserLoginBonus(1, uid.int, preset.id).let { db.userLoginBonus.save(it) }
//                if (bonus.isFinished) return@forEach
//
//                // last login is 24 hours+ ago
//                if (bonus.lastUpdateDate.toEpochSecond(ZoneOffset.ofHours(0)) <
//                    (LocalDateTime.now().minusHours(24).toEpochSecond(ZoneOffset.ofHours(0)))
//                ) {
//                    var bCount = bonus.bonusCount + 1
//                    val lastUpdate = LocalDateTime.now()
//                    val allLoginBonus = db.gameLoginBonus.findGameLoginBonus(1, preset.id)
//                        .ifEmpty { return@forEach }
//                    val maxNeededDays = allLoginBonus[0].needLoginDayCount
//
//                    // if all items are redeemed, then don't show the login bonuses.
//                    var finished = false
//                    if (bCount > maxNeededDays) {
//                        if (preset.id < 3000) bCount = 1
//                        else finished = true
//                    }
//                    db.gameLoginBonus.findByRequiredDays(1, preset.id, bCount)?.let {
//                        db.userItem.save(UserItem(6, it.presentId, it.itemNum).apply { user = u })
//                    }
//                    val toSave = db.userLoginBonus.findLoginBonus(uid.int, 1, preset.id)
//                        ?: UserLoginBonus().apply { user = uid.int; presetId = preset.id; version = 1 }
//
//                    db.userLoginBonus.save(toSave.apply {
//                        bonusCount = bCount
//                        lastUpdateDate = lastUpdate
//                        isWatched = false
//                        isFinished = finished
//                    })
//                }
//            }
//        }
//        process()

        """{"returnCode":"1"}"""
    }

    // NOTE: no-op APIs moved to respect encryption
    "UpsertClientBookkeeping" static { """{"returnCode":1, "apiName":"UpsertClientBookkeepingApi"}""" }
    "UpsertClientDevelop" static { """{"returnCode":1, "apiName":"UpsertClientDevelopApi"}""" }
    "UpsertClientError" static { """{"returnCode":1, "apiName":"UpsertClientErrorApi"}""" }
    "UpsertClientSetting" static { """{"returnCode":1, "apiName":"UpsertClientSettingApi"}""" }
    "UpsertClientTestmode" static { """{"returnCode":1, "apiName":"UpsertClientTestmodeApi"}""" }
    "CreateToken" static { """{"returnCode":1, "apiName":"CreateTokenApi"}""" }
    "RemoveToken" static { """{"returnCode":1, "apiName":"RemoveTokenApi"}""" }
    "UpsertClientUpload" static { """{"returnCode":1, "apiName":"UpsertClientUploadApi"}""" }
    "PrinterLogin" static { """{"returnCode":1, "apiName":"PrinterLoginApi"}""" }
    "PrinterLogout" static { """{"returnCode":1, "apiName":"PrinterLogoutApi"}""" }
    "Ping" static { """{"returnCode":1, "apiName":"Ping"}""" }
    "GameLogout" static { """{"returnCode":1, "apiName":"GameLogoutApi"}""" }
    "RemoveMatchingMember" static { """{"returnCode":1, "apiName":"RemoveMatchingMemberApi"}""" }
    "UpsertClientPlayTime" static { """{"returnCode":1, "apiName":"UpsertClientPlayTimeApi"}""" }
    "UpsertClientGameStart" static { """{"returnCode":1, "apiName":"UpsertClientGameStartApi"}""" }
    "UpsertClientGameEnd" static { """{"returnCode":1, "apiName":"UpsertClientGameEndApi"}""" }

}
