package icu.samnyan.aqua.sega.chusan.model.userdata

import jakarta.persistence.Entity
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint

@Entity(name = "ChusanUserFavorite")
@Table(name = "chusan_user_favorite", uniqueConstraints = [UniqueConstraint(columnNames = ["user_id", "fav_type", "item_kind", "item_id"])])
class Chu3UserFavorite(
    var favType: Int = 0,
    var itemKind: Int = 0,
    var itemId: Int = 0
) : Chu3UserEntity() {
    companion object {
        const val FAV_TYPE_ITEM = 0
        const val FAV_TYPE_COLLECTION = 1
    }
}
