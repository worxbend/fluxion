package io.worxbend.lodeember.client.sprite;

/** Lets tests of other packages ask what is drawn. */
public final class KnownSprites {
    private static final SpriteBook BOOK = new SpriteBook();

    private KnownSprites() {}

    /** Is there a picture for this id in any look or animation? */
    public static boolean has(String id) {
        return BOOK.reels().keySet().stream().anyMatch(k -> k.startsWith(id + "/") || k.startsWith(id + "@"));
    }

    /** Is there a picture made for this very animation, not a stand-in? */
    public static boolean moves(String id, String anim) {
        return BOOK.reels().containsKey(id + "/" + anim);
    }

}
