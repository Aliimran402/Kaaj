package app.kaaj.credential.internal;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

import app.kaaj.credential.DocumentType;
import app.kaaj.credential.internal.CredentialReading.Kind;

/**
 * M1-1's evaluation set: 30 made-up documents drawn with Java2D, 15 private vocational certificates and
 * 15 private training certificates, each with what a correct reading must find. A third of them are slightly turned, a third
 * pale and soft, as phone photos are. Every document says it is a sample for software testing: the people, numbers and
 * institutes are invented. The same set every time (no randomness).
 */
final class CredentialEvalSamples {

    /** One document and the reading it must give. {@code expiry} null: the document has no last day. */
    record Sample(String id, DocumentType type, Kind kind, String name, String number, String category,
                  LocalDate issue, LocalDate expiry, byte[] jpeg) {}

    private static final String[] NAMES = {
            "Md. Rahim Uddin", "Shirin Akter", "Abdul Karim", "Nasrin Sultana", "Jamal Hossain", "Rokeya Begum",
            "Sohel Rana", "Moni Akter", "Kamal Mia", "Rina Khatun", "Habibur Rahman", "Taslima Akter",
            "Mizanur Rahman", "Shahida Parvin", "Anwar Hossain", "Farida Yasmin", "Rafiqul Islam", "Morjina Begum",
            "Delwar Hossain", "Salma Khatun", "Babul Mia", "Kulsum Akter", "Nurul Amin", "Hasina Begum",
            "Aminul Haque", "Parvin Sultana", "Belal Uddin", "Josna Akter", "Shafiqul Alam", "Lovely Akter"};
    private static final String[] TRADES = {"Electrical Installation and Maintenance", "Plumbing", "Welding",
            "Industrial Sewing Machine Operation", "Refrigeration and Air Conditioning", "Masonry"};
    private static final String[] COURSES = {"Professional Driving", "Food Safety and Hygiene",
            "Basic Computer Operation", "Security Guard Training", "Garment Quality Inspection", "Housekeeping"};
    private static final DateTimeFormatter CERT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private CredentialEvalSamples() {}

    static List<Sample> all() {
        List<Sample> samples = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            samples.add(certificate(i, i < 15 ? DocumentType.PRIVATE_VOCATIONAL_CERT : DocumentType.PRIVATE_TRAINING_CERT));
        }
        return samples;
    }

    private static Sample certificate(int i, DocumentType type) {
        boolean vocational = type == DocumentType.PRIVATE_VOCATIONAL_CERT;
        int k = i % 6;
        String subject = vocational ? TRADES[k] : COURSES[k];
        String number = vocational ? "PVA-%s-%d-%06d".formatted(initials(subject), 2 + k % 3, 4_512 + i * 977)
                : "STI/%d/%04d".formatted(2021 + k % 4, 815 + i * 31);
        LocalDate issue = LocalDate.of(2021 + k % 4, 2 + k, 10 + k);

        BufferedImage page = new BufferedImage(1400, 990, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = start(page, new Color(253, 250, 240));
        g.setColor(new Color(150, 110, 30));
        g.setStroke(new BasicStroke(10));
        g.drawRect(30, 30, page.getWidth() - 60, page.getHeight() - 60);
        g.setColor(Color.BLACK);
        center(g, page, vocational ? "Sample Private Vocational Academy" : "Sample Private Training Institute, Dhaka", 140, 34, true);
        center(g, page, vocational ? "VOCATIONAL SKILLS CERTIFICATE" : "CERTIFICATE OF COMPLETION", 220, 46, true);
        center(g, page, "This is to certify that", 320, 26, false);
        center(g, page, NAMES[i], 390, 44, true);
        center(g, page, vocational ? "has been assessed competent in" : "has successfully completed the course", 460, 26, false);
        center(g, page, vocational ? subject + " - Level " + (2 + k % 3) : subject + " (3 months)", 530, 34, true);
        text(g, "Certificate No: " + number, 120, 700, 26, true);
        text(g, "Date of Issue: " + CERT_DATE.format(issue), 120, 750, 26, false);
        text(g, "Authorised Signature", 1000, 760, 22, false);
        g.drawLine(980, 720, 1260, 720);
        footer(g, page, "SAMPLE FOR SOFTWARE TESTING - NOT A REAL CERTIFICATE");
        g.dispose();
        Kind kind = vocational ? Kind.PRIVATE_VOCATIONAL_CERT : Kind.PRIVATE_TRAINING_CERT;
        return new Sample("%s-%02d".formatted(vocational ? "vocational" : "training", i + 1), type, kind, NAMES[i],
                number, subject, issue, null, photo(page, i));
    }

    // ---------------------------------------------------------------- drawing

    private static Graphics2D start(BufferedImage image, Color background) {
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(background);
        g.fillRect(0, 0, image.getWidth(), image.getHeight());
        return g;
    }

    private static void text(Graphics2D g, String text, int x, int y, int size, boolean bold) {
        g.setFont(new Font(Font.SANS_SERIF, bold ? Font.BOLD : Font.PLAIN, size));
        g.drawString(text, x, y);
    }

    private static void center(Graphics2D g, BufferedImage image, String text, int y, int size, boolean bold) {
        g.setFont(new Font(Font.SERIF, bold ? Font.BOLD : Font.PLAIN, size));
        g.drawString(text, (image.getWidth() - g.getFontMetrics().stringWidth(text)) / 2, y);
    }

    private static void footer(Graphics2D g, BufferedImage image, String text) {
        g.setColor(new Color(180, 30, 30));
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
        g.drawString(text, (image.getWidth() - g.getFontMetrics().stringWidth(text)) / 2, image.getHeight() - 22);
    }

    private static String initials(String words) {
        StringBuilder out = new StringBuilder();
        for (String word : words.split("[ -]+")) if (Character.isUpperCase(word.charAt(0))) out.append(word.charAt(0));
        return out.toString();
    }

    /** As a phone photo: every third one turned a little, every third one pale and soft; then a JPEG. */
    private static byte[] photo(BufferedImage document, int i) {
        BufferedImage shot = document;
        if (i % 3 == 1) {
            shot = new BufferedImage(document.getWidth() + 80, document.getHeight() + 80, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = start(shot, new Color(90, 80, 70));
            AffineTransform turn = AffineTransform.getRotateInstance(Math.toRadians(i % 2 == 0 ? 2.5 : -2.5),
                    shot.getWidth() / 2.0, shot.getHeight() / 2.0);
            turn.translate(40, 40);
            g.drawImage(document, turn, null);
            g.dispose();
        } else if (i % 3 == 2) {
            float[] soft = new float[9];
            java.util.Arrays.fill(soft, 1f / 9);
            shot = new ConvolveOp(new Kernel(3, 3, soft), ConvolveOp.EDGE_NO_OP, null).filter(document, null);
            Graphics2D g = shot.createGraphics();
            g.setColor(new Color(255, 255, 255, 70));
            g.fillRect(0, 0, shot.getWidth(), shot.getHeight());
            g.dispose();
        }
        return jpeg(shot);
    }

    private static byte[] jpeg(BufferedImage image) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) {
            ImageWriteParam params = writer.getDefaultWriteParam();
            params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            params.setCompressionQuality(0.8f);
            writer.setOutput(out);
            writer.write(null, new IIOImage(image, null, null), params);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }
}
