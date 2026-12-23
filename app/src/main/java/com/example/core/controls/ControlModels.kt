package com.example.core.controls

import com.example.core.network.NetworkModule
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Types
import java.util.UUID

@JsonClass(generateAdapter = true)
data class ControlButtonConfig(
    val id: String = UUID.randomUUID().toString(),
    val label: String = "KEY",
    val iconName: String = "NONE",
    val keyCode: Int = LwjglKeys.KEY_SPACE,
    val secondaryKeyCode: Int = 0, // для макросов (например, Ctrl+W)
    val isMouseButton: Boolean = false,
    val xFraction: Float = 0.5f, // 0f..1f по ширине контейнера
    val yFraction: Float = 0.5f, // 0f..1f по высоте контейнера
    val widthDp: Float = 62f,
    val heightDp: Float = 62f,
    val opacity: Float = 0.82f,
    val cornerRadiusPercent: Int = 26, // 50 = круг
    val colorHex: Long = 0xFF1F2732,
    val borderColorHex: Long = 0xFF2EE59D,
    val mode: String = ControlMode.HOLD.name,
    val macroText: String = ""
)

enum class ControlMode(val displayName: String) {
    HOLD("Удержание"),
    TOGGLE("Переключатель"),
    RADIAL("Радиальное меню")
}

object LwjglKeys {
    const val KEY_W = 87
    const val KEY_A = 65
    const val KEY_S = 83
    const val KEY_D = 68
    const val KEY_SPACE = 32
    const val KEY_LEFT_SHIFT = 340
    const val KEY_LEFT_CONTROL = 341
    const val KEY_E = 69
    const val KEY_Q = 81
    const val KEY_F = 70
    const val KEY_F3 = 292
    const val KEY_F5 = 294
    const val KEY_ESC = 256
    const val KEY_TAB = 258
    const val KEY_T = 84
    const val MOUSE_LEFT = 0
    const val MOUSE_RIGHT = 1
    const val MOUSE_MIDDLE = 2

    val allOptions: List<Pair<Int, String>> = listOf(
        KEY_W to "W (Вперёд)",
        KEY_A to "A (Влево)",
        KEY_S to "S (Назад)",
        KEY_D to "D (Вправо)",
        KEY_SPACE to "SPACE (Прыжок)",
        KEY_LEFT_SHIFT to "LSHIFT (Красться)",
        KEY_LEFT_CONTROL to "LCTRL (Бег)",
        KEY_E to "E (Инвентарь)",
        KEY_Q to "Q (Выбросить)",
        KEY_F to "F (Вторая рука)",
        KEY_F3 to "F3 (Отладка)",
        KEY_F5 to "F5 (Камера)",
        KEY_ESC to "ESC (Меню)",
        KEY_TAB to "TAB (Список игроков)",
        KEY_T to "T (Чат)"
    )

    val mouseOptions: List<Pair<Int, String>> = listOf(
        MOUSE_LEFT to "ЛКМ (Атака / Ломать)",
        MOUSE_RIGHT to "ПКМ (Использовать)",
        MOUSE_MIDDLE to "СКМ (Пипетка)"
    )

    fun labelFor(code: Int, isMouse: Boolean): String {
        val list = if (isMouse) mouseOptions else allOptions
        return list.firstOrNull { it.first == code }?.second ?: "KEY $code"
    }
}

object ControlLayoutSerializer {
    private val listType = Types.newParameterizedType(List::class.java, ControlButtonConfig::class.java)
    private val adapter by lazy { NetworkModule.moshi.adapter<List<ControlButtonConfig>>(listType) }

    fun toJson(buttons: List<ControlButtonConfig>): String = adapter.toJson(buttons)

    fun fromJson(json: String): List<ControlButtonConfig> {
        return runCatching { adapter.fromJson(json).orEmpty() }.getOrElse { emptyList() }
    }
}

object DefaultControlPresets {
    fun standardPreset(): List<ControlButtonConfig> = listOf(
        ControlButtonConfig(
            id = "btn_w", label = "W", iconName = "UP", keyCode = LwjglKeys.KEY_W,
            xFraction = 0.16f, yFraction = 0.50f, widthDp = 58f, heightDp = 58f
        ),
        ControlButtonConfig(
            id = "btn_a", label = "A", iconName = "LEFT", keyCode = LwjglKeys.KEY_A,
            xFraction = 0.08f, yFraction = 0.67f, widthDp = 58f, heightDp = 58f
        ),
        ControlButtonConfig(
            id = "btn_s", label = "S", iconName = "DOWN", keyCode = LwjglKeys.KEY_S,
            xFraction = 0.16f, yFraction = 0.67f, widthDp = 58f, heightDp = 58f
        ),
        ControlButtonConfig(
            id = "btn_d", label = "D", iconName = "RIGHT", keyCode = LwjglKeys.KEY_D,
            xFraction = 0.24f, yFraction = 0.67f, widthDp = 58f, heightDp = 58f
        ),
        ControlButtonConfig(
            id = "btn_shift", label = "SHF", iconName = "CROUCH", keyCode = LwjglKeys.KEY_LEFT_SHIFT,
            xFraction = 0.16f, yFraction = 0.84f, widthDp = 64f, heightDp = 48f,
            mode = ControlMode.TOGGLE.name, borderColorHex = 0xFFF5A623
        ),
        ControlButtonConfig(
            id = "btn_sprint", label = "RUN", iconName = "SPRINT", keyCode = LwjglKeys.KEY_LEFT_CONTROL,
            xFraction = 0.08f, yFraction = 0.44f, widthDp = 52f, heightDp = 48f,
            mode = ControlMode.TOGGLE.name, cornerRadiusPercent = 50, borderColorHex = 0xFF56CCF2
        ),
        ControlButtonConfig(
            id = "btn_atk", label = "ATK", iconName = "SWORD", keyCode = LwjglKeys.MOUSE_LEFT,
            isMouseButton = true, xFraction = 0.80f, yFraction = 0.50f, widthDp = 64f, heightDp = 64f,
            cornerRadiusPercent = 50, borderColorHex = 0xFFFF5E7E
        ),
        ControlButtonConfig(
            id = "btn_use", label = "USE", iconName = "HAND", keyCode = LwjglKeys.MOUSE_RIGHT,
            isMouseButton = true, xFraction = 0.90f, yFraction = 0.64f, widthDp = 60f, heightDp = 60f,
            cornerRadiusPercent = 50, borderColorHex = 0xFF56CCF2
        ),
        ControlButtonConfig(
            id = "btn_jump", label = "JMP", iconName = "JUMP", keyCode = LwjglKeys.KEY_SPACE,
            xFraction = 0.82f, yFraction = 0.82f, widthDp = 68f, heightDp = 68f,
            cornerRadiusPercent = 50, borderColorHex = 0xFF2EE59D
        ),
        ControlButtonConfig(
            id = "btn_inv", label = "E", iconName = "INV", keyCode = LwjglKeys.KEY_E,
            xFraction = 0.92f, yFraction = 0.16f, widthDp = 48f, heightDp = 48f,
            cornerRadiusPercent = 20, borderColorHex = 0xFFB388FF
        ),
        ControlButtonConfig(
            id = "btn_esc", label = "ESC", iconName = "MENU", keyCode = LwjglKeys.KEY_ESC,
            xFraction = 0.07f, yFraction = 0.16f, widthDp = 52f, heightDp = 42f,
            cornerRadiusPercent = 20, borderColorHex = 0xFF9AA5B4
        ),
        ControlButtonConfig(
            id = "btn_radial", label = "СЛОТ", iconName = "RADIAL", keyCode = LwjglKeys.KEY_F,
            xFraction = 0.50f, yFraction = 0.16f, widthDp = 62f, heightDp = 42f,
            mode = ControlMode.RADIAL.name, cornerRadiusPercent = 50, borderColorHex = 0xFFF5A623
        )
    )

    fun pvpPreset(): List<ControlButtonConfig> = standardPreset() + listOf(
        ControlButtonConfig(
            id = "btn_f5", label = "F5", keyCode = LwjglKeys.KEY_F5,
            xFraction = 0.80f, yFraction = 0.16f, widthDp = 48f, heightDp = 44f,
            borderColorHex = 0xFF2EE59D
        ),
        ControlButtonConfig(
            id = "btn_q", label = "Q", keyCode = LwjglKeys.KEY_Q,
            xFraction = 0.70f, yFraction = 0.78f, widthDp = 48f, heightDp = 48f,
            cornerRadiusPercent = 50, borderColorHex = 0xFFFF9F43
        ),
        ControlButtonConfig(
            id = "btn_macro_wtap", label = "W+C", keyCode = LwjglKeys.KEY_W,
            secondaryKeyCode = LwjglKeys.KEY_LEFT_CONTROL,
            xFraction = 0.25f, yFraction = 0.44f, widthDp = 56f, heightDp = 46f,
            borderColorHex = 0xFFFF5E7E, macroText = "CTRL+W"
        )
    )
}
