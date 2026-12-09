package com.pm.urlshortner.util;


import org.junit.jupiter.api.Test;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class Base62EncoderTest {

    @Test
    void encode_handlesBoundaryAndKnownValues() {
        assertEquals("0", Base62Encoder.encode(0));
        assertEquals("Z", Base62Encoder.encode(61));
        assertEquals("10", Base62Encoder.encode(62));
        assertEquals("q0U", Base62Encoder.encode(100_000));
    }

    @Test
    void encode_producesUniqueCodesForSequenceRange() {
        Set<String> codes = new HashSet<>();
        for (long i = 100_000; i < 100_500; i++) {
            assertTrue(codes.add(Base62Encoder.encode(i)));
        }
        assertEquals(500, codes.size());
    }
}