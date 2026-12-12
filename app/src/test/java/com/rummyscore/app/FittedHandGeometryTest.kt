package com.rummyscore.app
import com.rummyscore.app.online.fitHand
import com.rummyscore.app.online.groupKind
import com.rummyscore.app.online.groupValidationLabel
import org.junit.Assert.*
import org.junit.Test

class FittedHandGeometryTest {
    @Test fun allPhysicalCardsFitAtPhoneWidthsWithoutLosingReadableCorners() {
        for(width in listOf(440f,512f,576f,720f,864f))for(groups in listOf(listOf(14),listOf(13),listOf(1,3,3,3,4),listOf(3,3,3,4),listOf(7,7))) {
            val fit=fitHand(groups,width,72f)
            assertTrue(fit.groupWidths.sum()+fit.gap*(groups.size-1)<=width+.01f)
            assertTrue(fit.cardWidth>30f)
            if(groups.sum()>groups.size)assertTrue(fit.stride>=fit.cardWidth*.38f-.01f)
        }
    }
    @Test fun invalidDimensionsAreRejected() {
        try {fitHand(listOf(0),640f,72f);fail("Empty group accepted")}catch(expected:IllegalArgumentException){}
        try {fitHand(listOf(13),0f,72f);fail("Zero width accepted")}catch(expected:IllegalArgumentException){}
    }
    @Test fun invalidSetAndSequenceLabelsUseRealValidation() {
        val run=listOf("0:H:5","0:H:9","0:H:7")
        assertEquals("Invalid sequence",groupValidationLabel(run,groupKind(run,2),2))
        val duplicate=listOf("0:S:13","1:S:13","0:H:13")
        assertEquals("Invalid set",groupValidationLabel(duplicate,groupKind(duplicate,2),2))
        val pure=listOf("0:S:4","0:S:5","0:S:6")
        assertEquals("Pure sequence",groupValidationLabel(pure,groupKind(pure,2),2))
    }
}
