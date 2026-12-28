package com.bi3bju.rattlegram_plus;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

public class PictureCodecTest {
    private static byte[] imageBytes(int length) {
        byte[] data = new byte[length];
        for (int i = 0; i < data.length; ++i)
            data[i] = (byte) ((i * 73 + 19) & 0xff);
        return data;
    }

    private static void roundTrip(byte[] image, boolean encrypted, int packetChars) throws Exception {
        List<String> packets = PictureCodec.buildPackets(image, encrypted, packetChars, 0x1234);
        assertTrue("some parts", !packets.isEmpty());
        for (String packet : packets) {
            assertTrue("part length " + packet.length() + " must fit " + packetChars,
                    packet.length() <= packetChars);
            assertEquals("encryption flag", encrypted, PictureCodec.isEncrypted(packet));
            assertTrue("valid decodable part", PictureCodec.parse(packet) != null);
        }
        PictureCodec.Assembly assembly = null;
        // Feed the parts backwards to prove that Reed-Solomon assembly does not need order.
        for (int i = packets.size() - 1; i >= 0; --i) {
            PictureCodec.Packet part = PictureCodec.parse(packets.get(i));
            assertNotNull(part);
            if (assembly == null)
                assembly = new PictureCodec.Assembly(part);
            assertTrue(assembly.matches(part));
            assembly.add(part);
        }
        assertNotNull(assembly);
        assertTrue(assembly.complete());
        assertArrayEquals(image, assembly.assemble());
    }

    @Test
    public void plainPicturesRoundTripInBothPartSizes() throws Exception {
        byte[] image = imageBytes(700);
        roundTrip(image, false, PictureCodec.FAST_PACKET_CHARS);
        roundTrip(image, false, PictureCodec.ROBUST_PACKET_CHARS);
    }

    @Test
    public void encryptedPicturesRoundTripInBothPartSizes() throws Exception {
        byte[] image = imageBytes(400);
        roundTrip(image, true, PictureCodec.FAST_ENCRYPTED_PACKET_CHARS);
        roundTrip(image, true, PictureCodec.ROBUST_ENCRYPTED_PACKET_CHARS);
    }

    @Test
    public void encryptedPartsFitModes17And19() throws Exception {
        byte[] image = imageBytes(1500);
        for (String part : PictureCodec.buildPackets(image, true, PictureCodec.FAST_ENCRYPTED_PACKET_CHARS, 7))
            assertTrue("fast encrypted part must fit mode 17 (134 plaintext bytes)", part.length() <= 134);
        for (String part : PictureCodec.buildPackets(image, true, PictureCodec.ROBUST_ENCRYPTED_PACKET_CHARS, 7))
            assertTrue("robust encrypted part must fit mode 19 (49 plaintext bytes)", part.length() <= 49);
    }

    @Test(expected = IllegalArgumentException.class)
    public void tooManyPartsAreRejected() throws Exception {
        // Robust encrypted parts carry only 27 bytes each, so this needs more than 255 parts.
        PictureCodec.buildPackets(imageBytes(7000), true, PictureCodec.ROBUST_ENCRYPTED_PACKET_CHARS, 1);
    }
}
