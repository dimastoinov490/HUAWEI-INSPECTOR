package com.huawei.routerinspector

import com.huawei.routerinspector.hilink.HuaweiJsonCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** JSON flattening fixtures mirrored from web/src/core/hilink/HuaweiPayloadParser.ts. */
class HuaweiJsonCodecParityTest {
    @Test
    fun flat_fields_include_nested_objects_and_first_scalar_array_value() {
        val fields = HuaweiJsonCodec.parseFlatFields(
            """{"device":{"model":" E5576-322 "},"labels":[" first ","second"],"nested":[{"id":1},{"id":2}]}"""
        )
        assertEquals(" E5576-322 ", fields["model"])
        assertEquals(" first ", fields["labels"])
        assertEquals("1", fields["id"])
        assertFalse(fields.containsKey("device.model"))
    }

    @Test
    fun root_json_array_is_flattened_like_web_parser() {
        val fields = HuaweiJsonCodec.parseFlatFields("""[{"State":1},{"State":0,"Name":"router"}]""")
        assertEquals("1", fields["State"])
        assertEquals("router", fields["Name"])
    }

    @Test
    fun json_object_array_flattens_nested_fields_and_scalar_arrays() {
        val rows = HuaweiJsonCodec.parseObjectArray(
            """{"rows":[{"meta":{"name":"Guest"},"tags":["wifi","guest"]}]}""",
            listOf("rows")
        )
        assertEquals("Guest", rows.single()["name"])
        assertEquals("wifi", rows.single()["tags"])
    }
}
