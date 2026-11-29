package com.foliopdf.feature.editor

import com.foliopdf.core.data.model.NormalizedPoint
import org.junit.Assert.assertEquals
import org.junit.Test

class MeasurementScaleUnitTests {

    @Test
    fun calibratedDistanceAndArea_computeAccurateRealWorldValues() {
        // 72 pt = 2.54 cm, so a 283.4646 pt square is 10 cm x 10 cm on page
        val tenCmInPt = (10f / 2.54f) * 72f
        val scale = MeasurementScale(pageCm = 1f, realWorldPerPageCm = 2f, unit = "m") // 1 cm = 2 m -> 10 cm = 20 m

        val dist = scale.measureDistance(
            NormalizedPoint(0f, 0f),
            NormalizedPoint(1f, 0f),
            pageWidthPt = tenCmInPt,
            pageHeightPt = tenCmInPt,
        )
        assertEquals(20.0f, dist, 0.05f)

        val square = listOf(
            NormalizedPoint(0f, 0f),
            NormalizedPoint(1f, 0f),
            NormalizedPoint(1f, 1f),
            NormalizedPoint(0f, 1f),
        )
        val area = scale.measureArea(square, pageWidthPt = tenCmInPt, pageHeightPt = tenCmInPt)
        assertEquals(400.0f, area, 0.5f)
    }
}
