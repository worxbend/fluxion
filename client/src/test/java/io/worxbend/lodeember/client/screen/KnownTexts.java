package io.worxbend.lodeember.client.screen;

/** Lets tests of other packages ask what has words. */
public final class KnownTexts {
    private KnownTexts() {}

    public static boolean message(String id) {
        return !Texts.message(id).equals(id);
    }

    public static boolean channel(String id) {
        return !Texts.channel(id).equals(id);
    }
}
