package app.yomu.data.source.lnreader

import app.yomu.source.Filter
import app.yomu.source.FilterList
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Bidirectional mapper between LNReader v3 plugin filter definitions (`filters` JSON object)
 * and Yomu's declarative [FilterList].
 */
internal object LnFilterMapper {
    private const val TYPE_TEXT = "Text"
    private const val TYPE_TEXT_INPUT = "TextInput"
    private const val TYPE_PICKER = "Picker"
    private const val TYPE_SWITCH = "Switch"
    private const val TYPE_CHECKBOX = "Checkbox"
    private const val TYPE_CHECKBOX_GROUP = "CheckboxGroup"
    private const val TYPE_XCHECKBOX = "XCheckbox"
    private const val TYPE_EXCLUDABLE_GROUP = "ExcludableCheckboxGroup"

    data class FilterSpec(
        val key: String,
        val label: String,
        val type: String,
        val defaultJson: JsonElement?,
        val options: List<Option> = emptyList(),
    )

    data class Option(val label: String, val value: String)

    fun parseSpecs(filtersObj: JsonObject?): List<FilterSpec> {
        if (filtersObj == null || filtersObj.isEmpty()) return emptyList()
        val out = ArrayList<FilterSpec>(filtersObj.size)
        for ((key, raw) in filtersObj) {
            val obj = raw as? JsonObject ?: continue
            val type = obj["type"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (type.isEmpty()) continue
            val label = obj["label"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: key
            val options = (obj["options"] as? JsonArray).orEmpty().mapNotNull { el ->
                val optObj = el as? JsonObject ?: return@mapNotNull null
                val optLabel = optObj["label"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                val optValue = optObj["value"]?.jsonPrimitive?.contentOrNull ?: optLabel
                Option(optLabel, optValue)
            }
            out += FilterSpec(
                key = key,
                label = label,
                type = type,
                defaultJson = obj["value"],
                options = options,
            )
        }
        return out
    }

    fun toFilterList(specs: List<FilterSpec>): FilterList {
        if (specs.isEmpty()) return FilterList()
        val filters = specs.mapNotNull { spec ->
            when (spec.type) {
                TYPE_TEXT, TYPE_TEXT_INPUT -> {
                    val def = (spec.defaultJson as? JsonPrimitive)?.contentOrNull.orEmpty()
                    Filter.Text(spec.label, def)
                }
                TYPE_SWITCH -> {
                    val def = (spec.defaultJson as? JsonPrimitive)?.booleanOrNull ?: false
                    Filter.CheckBox(spec.label, def, key = spec.key)
                }
                TYPE_PICKER -> {
                    if (spec.options.isEmpty()) return@mapNotNull null
                    val defVal = (spec.defaultJson as? JsonPrimitive)?.contentOrNull
                    val idx = spec.options.indexOfFirst { it.value == defVal }.coerceAtLeast(0)
                    Filter.Select(
                        name = spec.label,
                        values = spec.options.map { it.label },
                        state = idx,
                        keys = spec.options.map { it.value },
                    )
                }
                TYPE_CHECKBOX, TYPE_CHECKBOX_GROUP -> {
                    if (spec.options.isEmpty()) return@mapNotNull null
                    val selected = (spec.defaultJson as? JsonArray).orEmpty()
                        .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                        .toSet()
                    Filter.Group(
                        name = spec.label,
                        filters = spec.options.map { opt ->
                            Filter.CheckBox(opt.label, opt.value in selected, key = opt.value)
                        },
                    )
                }
                TYPE_XCHECKBOX, TYPE_EXCLUDABLE_GROUP -> {
                    if (spec.options.isEmpty()) return@mapNotNull null
                    val valObj = spec.defaultJson as? JsonObject
                    val included = (valObj?.get("include") as? JsonArray).orEmpty()
                        .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                        .toSet()
                    val excluded = (valObj?.get("exclude") as? JsonArray).orEmpty()
                        .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                        .toSet()
                    Filter.Group(
                        name = spec.label,
                        filters = spec.options.map { opt ->
                            val state = when {
                                opt.value in included -> Filter.TriState.INCLUDE
                                opt.value in excluded -> Filter.TriState.EXCLUDE
                                else -> Filter.TriState.IGNORE
                            }
                            Filter.TriState(opt.label, state, key = opt.value)
                        },
                    )
                }
                else -> null
            }
        }
        return FilterList(filters)
    }

    /**
     * Serializes the active [FilterList] back into LNReader v3 `filters` payload:
     * `{ "<key>": { "type": "<type>", "value": <value> } }`.
     */
    fun toLnFiltersJson(specs: List<FilterSpec>, filters: FilterList): JsonObject {
        if (specs.isEmpty()) return JsonObject(emptyMap())
        val byLabel = filters.list.associateBy { it.name }
        return buildJsonObject {
            for (spec in specs) {
                val active = byLabel[spec.label]
                val valueEl: JsonElement = when (spec.type) {
                    TYPE_TEXT, TYPE_TEXT_INPUT -> {
                        val v = (active as? Filter.Text)?.state
                            ?: (spec.defaultJson as? JsonPrimitive)?.contentOrNull.orEmpty()
                        JsonPrimitive(v)
                    }
                    TYPE_SWITCH -> {
                        val v = (active as? Filter.CheckBox)?.state
                            ?: (spec.defaultJson as? JsonPrimitive)?.booleanOrNull ?: false
                        JsonPrimitive(v)
                    }
                    TYPE_PICKER -> {
                        val v = (active as? Filter.Select)?.selectedKey
                            ?: (spec.defaultJson as? JsonPrimitive)?.contentOrNull
                            ?: spec.options.firstOrNull()?.value.orEmpty()
                        JsonPrimitive(v)
                    }
                    TYPE_CHECKBOX, TYPE_CHECKBOX_GROUP -> {
                        val group = active as? Filter.Group
                        if (group != null) {
                            buildJsonArray {
                                group.filters.filterIsInstance<Filter.CheckBox>()
                                    .filter { it.state }
                                    .forEach { add(JsonPrimitive(it.key)) }
                            }
                        } else {
                            (spec.defaultJson as? JsonArray) ?: JsonArray(emptyList())
                        }
                    }
                    TYPE_XCHECKBOX, TYPE_EXCLUDABLE_GROUP -> {
                        val group = active as? Filter.Group
                        if (group != null) {
                            val tris = group.filters.filterIsInstance<Filter.TriState>()
                            buildJsonObject {
                                put(
                                    "include",
                                    buildJsonArray {
                                        tris.filter { it.state == Filter.TriState.INCLUDE }
                                            .forEach { add(JsonPrimitive(it.key)) }
                                    },
                                )
                                put(
                                    "exclude",
                                    buildJsonArray {
                                        tris.filter { it.state == Filter.TriState.EXCLUDE }
                                            .forEach { add(JsonPrimitive(it.key)) }
                                    },
                                )
                            }
                        } else {
                            (spec.defaultJson as? JsonObject) ?: buildJsonObject {
                                put("include", JsonArray(emptyList()))
                                put("exclude", JsonArray(emptyList()))
                            }
                        }
                    }
                    else -> continue
                }
                put(
                    spec.key,
                    buildJsonObject {
                        put("type", spec.type)
                        put("value", valueEl)
                    },
                )
            }
        }
    }
}
