package br.com.telico.grade_service.service;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Lightweight, zero-dependency PDF 1.4 structured document renderer (ADR 0010, Sprint 33 — #117).
 * Emits selectable vector text with WinAnsiEncoding, /Title, /Lang, /DisplayDocTitle,
 * institutional branding header, automatic pagination (Page X of Y), template version footer,
 * and an explicit non-official transcript disclaimer.
 */
public final class InstitutionalPdfRenderer {

    public static final String TEMPLATE_VERSION = "EduTrack Template v1.0";
    public static final String DISCLAIMER =
            "Internal conference document - not an officially signed legal academic transcript.";

    private static final int PAGE_WIDTH = 595;
    private static final int PAGE_HEIGHT = 842;
    private static final int MARGIN_X = 48;
    private static final int TOP_Y = 790;
    private static final int FOOTER_Y = 44;
    private static final int LINE_HEIGHT = 15;
    private static final int MAX_CHARS_PER_LINE = 86;

    private InstitutionalPdfRenderer() {
    }

    public static byte[] renderDocument(
            String title,
            String schoolBranding,
            String subtitle,
            String languageTag,
            List<String> bodyLines
    ) {
        String safeLang = (languageTag == null || languageTag.isBlank()) ? "pt-BR" : languageTag.trim();
        String safeSchool = (schoolBranding == null || schoolBranding.isBlank())
                ? "EduTrack Institutional School"
                : schoolBranding.trim();

        List<String> wrappedLines = new ArrayList<>();
        for (String line : bodyLines) {
            if (line == null || line.isEmpty()) {
                wrappedLines.add("");
                continue;
            }
            String remaining = line;
            while (remaining.length() > MAX_CHARS_PER_LINE) {
                int cut = remaining.lastIndexOf(' ', MAX_CHARS_PER_LINE);
                if (cut <= 0) {
                    cut = MAX_CHARS_PER_LINE;
                }
                wrappedLines.add(remaining.substring(0, cut));
                remaining = remaining.substring(cut).trim();
            }
            wrappedLines.add(remaining);
        }

        int linesPerPage = 42;
        List<List<String>> pages = new ArrayList<>();
        if (wrappedLines.isEmpty()) {
            pages.add(List.of("(No records available)"));
        } else {
            for (int i = 0; i < wrappedLines.size(); i += linesPerPage) {
                pages.add(wrappedLines.subList(i, Math.min(i + linesPerPage, wrappedLines.size())));
            }
        }

        int totalPages = pages.size();
        // Object layout:
        // 1: Catalog (with /StructTreeRoot 6 0 R, /Lang, /MarkInfo, /DisplayDocTitle)
        // 2: Pages
        // 3: Font Regular (Helvetica)
        // 4: Font Bold (Helvetica-Bold)
        // 5: Info
        // 6: StructTreeRoot (/Type /StructTreeRoot /K [ 7 0 R ])
        // 7: StructElem (/Type /StructElem /S /Document /P 6 0 R)
        // Then for each page p (0..totalPages-1):
        //   pageObjId = 8 + p*2
        //   contentObjId = 9 + p*2
        int totalObjects = 7 + totalPages * 2;
        List<byte[]> objects = new ArrayList<>(totalObjects);

        StringBuilder kids = new StringBuilder();
        for (int p = 0; p < totalPages; p++) {
            kids.append(8 + p * 2).append(" 0 R ");
        }

        objects.add(("<< /Type /Catalog /Pages 2 0 R /StructTreeRoot 6 0 R /Lang (" + escapePdf(safeLang)
                + ") /MarkInfo << /Marked true >> /ViewerPreferences << /DisplayDocTitle true >> >>")
                .getBytes(StandardCharsets.ISO_8859_1));
        objects.add(("<< /Type /Pages /Kids [ " + kids + "] /Count " + totalPages + " >>")
                .getBytes(StandardCharsets.ISO_8859_1));
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>"
                .getBytes(StandardCharsets.ISO_8859_1));
        objects.add("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>"
                .getBytes(StandardCharsets.ISO_8859_1));
        objects.add(("<< /Title (" + escapePdf(title)
                + ") /Author (" + escapePdf(safeSchool)
                + ") /Subject (" + escapePdf(subtitle != null ? subtitle : title)
                + ") /Creator (" + escapePdf(TEMPLATE_VERSION) + ") >>")
                .getBytes(StandardCharsets.ISO_8859_1));
        objects.add("<< /Type /StructTreeRoot /K [ 7 0 R ] >>".getBytes(StandardCharsets.ISO_8859_1));
        objects.add(("<< /Type /StructElem /S /Document /P 6 0 R /T (" + escapePdf(title) + ") >>")
                .getBytes(StandardCharsets.ISO_8859_1));

        String generatedStamp = "Generated: " + Instant.now();

        for (int p = 0; p < totalPages; p++) {
            int pageObjId = 8 + p * 2;
            int contentObjId = 9 + p * 2;
            objects.add(("<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + PAGE_WIDTH + " " + PAGE_HEIGHT
                    + "] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents " + contentObjId + " 0 R >>")
                    .getBytes(StandardCharsets.ISO_8859_1));

            StringBuilder stream = new StringBuilder();
            stream.append("BT\n");
            // Institutional branding header
            stream.append("/F2 13 Tf ").append(MARGIN_X).append(' ').append(TOP_Y).append(" Td (")
                    .append(escapePdf(safeSchool)).append(") Tj\n");
            stream.append("/F2 11 Tf 0 -18 Td (").append(escapePdf(title)).append(") Tj\n");
            stream.append("/F1 9 Tf 0 -14 Td (")
                    .append(escapePdf((subtitle != null ? subtitle + " | " : "") + generatedStamp))
                    .append(") Tj\n");
            stream.append("/F1 10 Tf 0 -22 Td\n");

            for (String line : pages.get(p)) {
                stream.append("(").append(escapePdf(line)).append(") Tj 0 -").append(LINE_HEIGHT).append(" Td\n");
            }
            stream.append("ET\n");

            // Footer with template version, disclaimer and pagination
            stream.append("BT\n");
            stream.append("/F1 8 Tf ").append(MARGIN_X).append(' ').append(FOOTER_Y + 12).append(" Td (")
                    .append(escapePdf(DISCLAIMER)).append(") Tj\n");
            stream.append("/F1 8 Tf 0 -12 Td (")
                    .append(escapePdf(TEMPLATE_VERSION + " | Page " + (p + 1) + " of " + totalPages))
                    .append(") Tj\n");
            stream.append("ET\n");

            byte[] streamBytes = stream.toString().getBytes(StandardCharsets.ISO_8859_1);
            ByteArrayOutputStream objBuf = new ByteArrayOutputStream();
            byte[] head = ("<< /Length " + streamBytes.length + " >>\nstream\n").getBytes(StandardCharsets.ISO_8859_1);
            byte[] tail = "\nendstream".getBytes(StandardCharsets.ISO_8859_1);
            objBuf.writeBytes(head);
            objBuf.writeBytes(streamBytes);
            objBuf.writeBytes(tail);
            objects.add(objBuf.toByteArray());
            // keep compiler happy about pageObjId readability
            if (pageObjId < 0) {
                throw new IllegalStateException();
            }
        }

        return assemblePdf(objects);
    }

    private static byte[] assemblePdf(List<byte[]> objects) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes("%PDF-1.4\n".getBytes(StandardCharsets.ISO_8859_1));
        int[] offsets = new int[objects.size() + 1];

        for (int i = 0; i < objects.size(); i++) {
            int objNum = i + 1;
            offsets[objNum] = out.size();
            out.writeBytes((objNum + " 0 obj\n").getBytes(StandardCharsets.ISO_8859_1));
            out.writeBytes(objects.get(i));
            out.writeBytes("\nendobj\n".getBytes(StandardCharsets.ISO_8859_1));
        }

        int xrefOffset = out.size();
        out.writeBytes(("xref\n0 " + (objects.size() + 1) + "\n").getBytes(StandardCharsets.ISO_8859_1));
        out.writeBytes("0000000000 65535 f \n".getBytes(StandardCharsets.ISO_8859_1));
        for (int i = 1; i <= objects.size(); i++) {
            out.writeBytes(String.format("%010d 00000 n \n", offsets[i]).getBytes(StandardCharsets.ISO_8859_1));
        }
        out.writeBytes(("trailer\n<< /Size " + (objects.size() + 1) + " /Root 1 0 R /Info 5 0 R >>\n"
                + "startxref\n" + xrefOffset + "\n%%EOF\n").getBytes(StandardCharsets.ISO_8859_1));
        return out.toByteArray();
    }

    private static String escapePdf(String raw) {
        if (raw == null) {
            return "";
        }
        // Replace characters outside ISO-8859-1 cleanly to keep WinAnsi streams valid
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == '\\' || c == '(' || c == ')') {
                sb.append('\\').append(c);
            } else if (c == '\r' || c == '\n' || c == '\t') {
                sb.append(' ');
            } else if (c >= 32 && c <= 255) {
                sb.append(c);
            } else if (c == '—' || c == '–') {
                sb.append('-');
            } else {
                sb.append('?');
            }
        }
        return sb.toString();
    }
}
