package net.vanfleteren.jazygit.kernel.toolkit.text;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.vavr.collection.List;
import org.junit.jupiter.api.Test;

class WordWrapTest {

    @Test
    void textThatFitsIsNotCut() {
        assertEquals(List.empty(), WordWrap.cuts("aaa bbb", 7));
        assertEquals(List.empty(), WordWrap.cuts("", 7));
    }

    @Test
    void aRowEndsAfterTheSpacesBeforeTheWordThatDoesNotFit() {
        assertEquals(List.of(4), WordWrap.cuts("aaa bbbb", 6));
        assertEquals(List.of(8), WordWrap.cuts("aaa bbb ccc ddd", 7));
        assertEquals(List.of(7), WordWrap.cuts("aa  b  cccc", 7));
    }

    @Test
    void theSpacesAfterAWordThatFitsHangAtTheEndOfItsRow() {
        assertEquals(List.of(8), WordWrap.cuts("aaa bbb ccc", 7));
        assertEquals(List.of(10), WordWrap.cuts("aaa bbb   ccc", 7));
    }

    @Test
    void spacesAtTheEndAreNoRowOfTheirOwn() {
        assertEquals(List.empty(), WordWrap.cuts("abc    ", 3));
    }

    @Test
    void aWordWiderThanARowIsCutWhereTheRowEnds() {
        assertEquals(List.of(4, 8), WordWrap.cuts("abcdefghij", 4));
        assertEquals(List.of(3, 7, 11), WordWrap.cuts("ab abcdefghij", 4));
    }

    @Test
    void aWordWithoutSpacesBreaksAfterItsLastPunctuationThatFits() {
        // As code is: a call with a long key, indented.
        assertEquals(List.of(29), WordWrap.cuts("    get(\"changes.dialog.diff.wrap.notRich\"),", 30));
        assertEquals(List.of(4, 8), WordWrap.cuts("a/b/c/d/e/f", 4));
        assertEquals(List.of(6), WordWrap.cuts("f(a,b,c)", 6));
        assertEquals(List.of(8), WordWrap.cuts("one-two-three", 8));
    }

    @Test
    void aSpaceIsPreferredToPunctuation() {
        assertEquals(List.of(4), WordWrap.cuts("aaa bb.cc.dd", 9));
    }

    @Test
    void theIndentationIsNoWordToBreakAfter() {
        assertEquals(List.of(6), WordWrap.cuts("    abcdefgh", 6));
    }

    @Test
    void aWideCharacterIsKeptWhole() {
        assertEquals(List.of(2, 4), WordWrap.cuts("日本語日本語", 5));
    }

    @Test
    void anEmojiIsKeptWhole() {
        // Each takes two columns and two characters.
        assertEquals(List.of(4), WordWrap.cuts("😀😀😀", 5));
    }

    @Test
    void aCharacterWiderThanTheRowTakesOneOfItsOwn() {
        assertEquals(List.of(1, 2), WordWrap.cuts("日本語", 1));
    }

    @Test
    void noRoomCutsNothing() {
        assertEquals(List.empty(), WordWrap.cuts("abc def", 0));
    }

    @Test
    void aLongLineIsCutIntoRowsAsWideAsTheRoom() {
        String text = "word ".repeat(10_000);

        List<Integer> cuts = WordWrap.cuts(text, 80);

        assertEquals(624, cuts.size());
        assertEquals(80, cuts.head());
    }
}
