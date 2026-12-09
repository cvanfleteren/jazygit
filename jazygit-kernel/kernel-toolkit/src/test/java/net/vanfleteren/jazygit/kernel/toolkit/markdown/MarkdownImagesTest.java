package net.vanfleteren.jazygit.kernel.toolkit.markdown;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.vavr.collection.HashMap;
import io.vavr.collection.List;
import io.vavr.collection.Vector;
import net.vanfleteren.jazygit.lib.image.Picture;
import org.junit.jupiter.api.Test;

/**
 * The images of Markdown as a short text that says one is there (ADR 82).
 */
class MarkdownImagesTest {

    private static final String SPINNER = "<img src=\"https://github.com/user-attachments/assets/5ac3\" width=\"14px\""
            + " height=\"14px\" style=\"vertical-align: middle; margin-left: 4px;\" />";

    @Test
    void anImgTagInTheTextIsALinkToItsSource() {
        assertEquals(
                "Claude Code is working… [\\[image\\]](<https://github.com/user-attachments/assets/5ac3>)",
                MarkdownImages.asLinks("Claude Code is working… " + SPINNER));
    }

    @Test
    void anImageSaysItsAltTextUnlessItSaysNoMoreThanImage() {
        assertEquals(
                "[\\[image: a red button\\]](<a.png>) and [\\[image\\]](<b.png>)",
                MarkdownImages.asLinks("<img alt='a red button' src=a.png> and <img alt=\"Image\" src=\"b.png\">"));
    }

    @Test
    void aMarkdownImageIsALinkToItsDestination() {
        assertEquals(
                "See [\\[image: the diff\\]](<https://x.io/d.png>).",
                MarkdownImages.asLinks("See ![the *diff*](https://x.io/d.png \"title\")."));
    }

    @Test
    void anImageInALinkIsOnlyText() {
        assertEquals(
                "[\\[image: build\\]](https://ci.io)",
                MarkdownImages.asLinks("[![build](https://ci.io/b.svg)](https://ci.io)"));
    }

    @Test
    void imgTagsOnLinesOfTheirOwnBecomeAParagraph() {
        assertEquals(
                "before\n\n[\\[image\\]](<a.png>)\n[\\[image\\]](<b.png>)\n\nafter",
                MarkdownImages.asLinks("before\n\n<img src=\"a.png\">\n<img src=\"b.png\">\n\nafter"));
    }

    @Test
    void otherHtmlAndAnImgTagWithItAreLeftAsTheyAre() {
        String markdown = "<p align=\"center\">\n<img src=\"a.png\">\n</p>";

        assertEquals(markdown, MarkdownImages.asLinks(markdown));
    }

    @Test
    void anImgTagInCodeIsLeftAsItIs() {
        String markdown = "Write `<img src=\"a.png\">`:\n\n```html\n<img src=\"a.png\">\n```";

        assertEquals(markdown, MarkdownImages.asLinks(markdown));
    }

    @Test
    void anImageWithoutASourceIsOnlyText() {
        assertEquals("\\[image\\]", MarkdownImages.asLinks("<img width=\"4\">"));
    }

    @Test
    void asTextAnImageIsOnlyWhatSaysItIsOne() {
        assertEquals(
                "Working… [image], see [image: the diff]",
                MarkdownImages.asText("Working… " + SPINNER + ", see ![the diff](d.png)"));
    }

    @Test
    void aPictureOfOneRowIsDrawnInTheTextAsAColumnForEachOfItsCells() {
        Picture icon = new Picture(4, 4, Vector.fill(16, 0xffe07828));

        MarkdownImages.Drawn drawn = MarkdownImages.drawn(
                "Working… " + SPINNER, HashMap.of("https://github.com/user-attachments/assets/5ac3", icon), 40);

        // 14 pixels wide and high, as its tag says: two columns of one row.
        assertEquals("Working… \uE000\uE000", drawn.markdown());
        assertEquals(List.of(icon.fit(2, 2, 40, Picture.MAX_ROWS)), drawn.pictures());
    }

    @Test
    void aPictureOfMoreRowsIsDrawnOnlyForAnImageThatIsAllThereIsOfItsParagraph() {
        Picture shot = new Picture(6, 4, Vector.fill(24, 0xff112233));
        HashMap<String, Picture> pictures = HashMap.of("a.png", shot, "b.png", shot);

        MarkdownImages.Drawn drawn = MarkdownImages.drawn("![shot](a.png)\n\nSee ![it](b.png) here.", pictures, 40);

        assertEquals(
                "\uE000".repeat(6) + "\\\n" + "\uE000".repeat(6) + "\n\nSee [\\[image: it\\]](<b.png>) here.",
                drawn.markdown());
        assertEquals(List.of(shot), drawn.pictures());
    }

    @Test
    void picturesInABlockOfHtmlAreParagraphsOfTheirOwnAndNoWiderThanTheRoomTheyHave() {
        Picture shot = new Picture(8, 2, Vector.fill(16, 0xff112233));

        MarkdownImages.Drawn drawn = MarkdownImages.drawn(
                "<img src=\"a.png\">\n<img src=\"b.png\">", HashMap.of("a.png", shot, "b.png", shot), 4);

        assertEquals("\n\n\uE000\uE000\uE000\uE000\n\n\n\n\n\uE001\uE001\uE001\uE001\n\n", drawn.markdown());
        assertEquals(2, drawn.pictures().size());
        assertEquals(4, drawn.pictures().head().width());
    }

    @Test
    void aCustomElementWhoseNameStartsWithImgIsNoImage() {
        String markdown = "Look <img-comparison-slider> here\n\n<img-comparison-slider>\n</img-comparison-slider>";

        assertEquals(markdown, MarkdownImages.asLinks(markdown));
    }

    @Test
    void imagesOfABodyWithCarriageReturnsAreReplacedWhereTheyAre() {
        assertEquals(
                "a\r\n\r\n[\\[image\\]](<a.png>)\r\n[\\[image\\]](<b.png>)",
                MarkdownImages.asLinks("a\r\n\r\n<img src=\"a.png\">\r\n<img src=\"b.png\">"));
    }

    @Test
    void anImageInAListItemOrAQuoteIsReplacedInIt() {
        assertEquals(
                "- [\\[image\\]](<a.png>)\n\n> see [\\[image: b\\]](<b.png>)",
                MarkdownImages.asLinks("- <img src=\"a.png\">\n\n> see ![b](b.png)"));
    }

    @Test
    void aTagWithOnlyAHeightKeepsTheShapeOfThePicture() {
        Picture wide = new Picture(100, 50, Vector.fill(5000, 0xff112233));

        MarkdownImages.Drawn drawn =
                MarkdownImages.drawn("<img height=\"16\" src=\"a.png\">", HashMap.of("a.png", wide), 100);

        // 16 pixels high is 2 of the picture, so 4 wide: no squashed strip of 100 by 2.
        assertEquals(List.of(4), drawn.pictures().map(Picture::width));
        assertEquals(List.of(2), drawn.pictures().map(Picture::height));
    }

    @Test
    void aPictureInAListItemKeepsItsBulletAndTwoOfThemStayApart() {
        Picture shot = new Picture(3, 4, Vector.fill(12, 0xff112233));

        MarkdownImages.Drawn drawn = MarkdownImages.drawn(
                "- <img src=\"a.png\">\n  <img src=\"b.png\">\n- next", HashMap.of("a.png", shot, "b.png", shot), 40);

        assertEquals(
                "- \uE000\uE000\uE000\\\n\uE000\uE000\uE000\\\n  \uE001\uE001\uE001\\\n\uE001\uE001\uE001\n- next",
                drawn.markdown());
    }

    @Test
    void aPictureInAQuoteOrListIsNarrowerByWhatTheyIndentItBy() {
        Picture shot = new Picture(40, 4, Vector.fill(160, 0xff112233));
        HashMap<String, Picture> pictures = HashMap.of("a.png", shot);

        assertEquals(
                List.of(40, 38, 36, 38, 37, 36, 33),
                List.of(
                                "![](a.png)",
                                "> ![](a.png)",
                                "> > ![](a.png)",
                                "- ![](a.png)",
                                "1. ![](a.png)",
                                "10. ![](a.png)",
                                "1. a\n   - > ![](a.png)")
                        .map(markdown -> MarkdownImages.drawn(markdown, pictures, 40)
                                .pictures()
                                .head()
                                .width()));
    }
}
