package com.dawray.edity.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportsTest {
    @Test fun saysNothingWhenEveryVideoOpens() = assertNull(Imports.problem(3, 3, false))

    @Test fun saysHowManyWereLeftOut() {
        assertTrue(Imports.problem(3, 2, false)!!.startsWith("1 of your 3 videos wouldn't open, so I left it out."))
        assertTrue(Imports.problem(4, 2, false)!!.startsWith("2 of your 4 videos wouldn't open, so I left them out."))
        assertTrue(Imports.problem(1, 0, false)!!.startsWith("That video wouldn't open."))
    }

    @Test fun aFullPhoneIsTheReasonGiven() =
        assertEquals("That video wouldn't open. Your phone is nearly full. Free up some space and try again.", Imports.problem(1, 0, true))
}
