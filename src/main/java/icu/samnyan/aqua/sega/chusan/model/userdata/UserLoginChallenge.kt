package icu.samnyan.aqua.sega.chusan.model.userdata;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.LocalDate

@Entity(name = "ChusanUserLoginChallenge")
@Table(name = "chusan_user_login_challenge")
class UserLoginChallenge : Chu3UserEntity() {
    var challengeId = 0
    var status = 0
    var count = 0
    var exLoopCount = 0
    var lastUpdateDate: String = LocalDate.now().toString()
    var isValid = true
}