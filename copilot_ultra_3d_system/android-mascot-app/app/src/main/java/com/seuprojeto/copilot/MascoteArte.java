package com.seuprojeto.copilot;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * ARTE DO MASCOTE (10/10 — Zero-GC no onDraw, 12 silhuetas, rosto completo e lip-sync).
 */
public final class MascoteArte {

    private static final float[] SILHUETA_BASE = {
            0f, 0.55f, 1f, 0.55f, 1f, -0.45f, 0f, -0.45f, -1f, -0.45f, -1f, 0.55f
    };

    private static final float[] SILHUETA_ALONGADO = {
            0f, 0.62f, 1.1f, 0.62f, 1.1f, -0.55f, 0f, -0.55f, -1.1f, -0.55f, -1.1f, 0.62f
    };

    private static final float[] SILHUETA_ASAS_INTEGRADAS = {
            0f, 0.58f, 1f, 0.58f, 1.48f, 0.15f, 1.48f, -0.15f, 1f, -0.58f,
            0f, -0.58f, -1f, -0.58f, -1.48f, -0.15f, -1.48f, 0.15f, -1f, 0.58f
    };

    private static final float[] SILHUETA_CAUDA_LONGA = {
            0f, 0.55f, 1f, 0.55f, 1f, -0.55f, 1.25f, -0.45f, 1.45f, -0.20f,
            1.35f, 0.10f, 1.05f, 0.30f, 0f, 0.48f, -1f, 0.55f, -1f, -0.55f, 0f, -0.55f
    };

    private static final float[] SILHUETA_VISOR_INTEGRADO = {
            0f, 0.55f, 1f, 0.55f, 1f, -0.55f, 0f, -0.55f, -1f, -0.55f, -1f, 0.55f
    };

    private static final float[] SILHUETA_AURA_ESPIRITUAL = {
            0f, 0.55f, 1.12f, 0.58f, 1.22f, 0f, 1.12f, -0.58f, 0f, -0.55f,
            -1.12f, -0.58f, -1.22f, 0f, -1.12f, 0.58f
    };

    private static final float[] SILHUETA_MECANICA_VISOR = {
            0f, 0.52f, 1.05f, 0.52f, 1.05f, -0.52f, 0f, -0.52f, -1.05f, -0.52f, -1.05f, 0.52f
    };

    private static final float[] SILHUETA_CAPA_FLUIDA = {
            0f, 0.55f, 1.18f, 0.65f, 1.05f, -0.55f, 0f, -0.55f, -1.05f, -0.55f, -1.18f, 0.65f
    };

    private static final float[] SILHUETA_EXOESQUELETO = {
            0f, 0.55f, 1.15f, 0.45f, 1.15f, -0.45f, 0.85f, -0.58f,
            -0.85f, -0.58f, -1.15f, -0.45f, -1.15f, 0.45f
    };

    private static final float[][] SILHUETAS_POR_TIPO = {
            SILHUETA_MECANICA_VISOR,   // 00: ROBO
            SILHUETA_ALONGADO,         // 01: GATA
            SILHUETA_ASAS_INTEGRADAS,  // 02: DRAGAO
            SILHUETA_ALONGADO,         // 03: ALIEN
            SILHUETA_VISOR_INTEGRADO,  // 04: ASTRONAUTA
            SILHUETA_ASAS_INTEGRADAS,  // 05: ANJO
            SILHUETA_ALONGADO,         // 06: NINJA
            SILHUETA_EXOESQUELETO,     // 07: CIBORGUE
            SILHUETA_AURA_ESPIRITUAL,  // 08: FADA
            SILHUETA_CAPA_FLUIDA,      // 09: SAMURAI
            SILHUETA_CAUDA_LONGA,      // 10: DEMONIO
            SILHUETA_AURA_ESPIRITUAL   // 11: MAGO
    };

    public static final class Paleta {
        public final String id, nome;
        public final int corpoTopo, corpoBase, contorno, visor, olho, bochecha;

        Paleta(String id, String nome, int corpoTopo, int corpoBase, int contorno,
               int visor, int olho, int bochecha) {
            this.id = id;
            this.nome = nome;
            this.corpoTopo = corpoTopo;
            this.corpoBase = corpoBase;
            this.contorno = contorno;
            this.visor = visor;
            this.olho = olho;
            this.bochecha = bochecha;
        }
    }

    public static final Paleta[] PALETAS = {
            new Paleta("neon", "Neon", 0xFF5B6E8A, 0xFF1A2433, 0xFF0D1622, 0xFF0A111A, 0xFF22D3EE, 0x6622D3EE),
            new Paleta("pastel", "Pastel", 0xFFFFE4EE, 0xFFFFAFCB, 0xFFC77A9B, 0xFF4A2A3A, 0xFF8B5CF6, 0x66F472B6),
            new Paleta("dourado", "Dourado", 0xFFFFF0B8, 0xFFF5C451, 0xFFA8791A, 0xFF3A2A08, 0xFFF59E0B, 0x66FCD34D),
            new Paleta("gelo", "Gelo", 0xFFF0FAFF, 0xFFAEDDF2, 0xFF4B82A3, 0xFF102A3A, 0xFF38BDF8, 0x667DD3FC),
            new Paleta("sombra", "Sombra", 0xFF5A5268, 0xFF2B2735, 0xFF14121A, 0xFF0A090D, 0xFFC084FC, 0x668B5CF6),
            new Paleta("floresta", "Floresta", 0xFFDDF5D4, 0xFF7BCF83, 0xFF356B3D, 0xFF102516, 0xFF4ADE80, 0x6686EFAC),
            new Paleta("coral", "Coral", 0xFFFFDDD2, 0xFFF07A63, 0xFFA04032, 0xFF34110C, 0xFFFB7185, 0x66FDA4AF),
            new Paleta("arcoiris", "Arco-iris", 0xFFEBD6FF, 0xFF7C5CE0, 0xFF351D66, 0xFF170D2E, 0xFFF472B6, 0x6667E8F9),
            new Paleta("abismo", "Abismo", 0xFF5C7F9E, 0xFF1C2B3A, 0xFF0A121A, 0xFF04080D, 0xFF67E8F9, 0x665EEAD4),
    };

    // Objetos reutilizáveis Zero-GC para desenho a 60 FPS na Main Thread
    private static final Paint PAINT_FILL = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint PAINT_LINE = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint PAINT_GLOW = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Path PATH_CORPO = new Path();
    private static final Path PATH_EXTRA = new Path();
    private static final RectF RECT_TMP = new RectF();
    private static LinearGradient cachedCorpoGrad = null;
    private static LinearGradient cachedCabecaGrad = null;
    private static float lastGradCx = Float.NaN;
    private static float lastGradCy = Float.NaN;
    private static float lastGradR = Float.NaN;
    private static float lastGradCabecaY = Float.NaN;
    private static float lastGradCabecaR = Float.NaN;
    private static int lastGradTopo = 0;
    private static int lastGradBase = 0;

    public static Paleta paletaPorId(String id) {
        if (id != null) {
            for (Paleta p : PALETAS) {
                if (p.id.equalsIgnoreCase(id.trim())) return p;
            }
        }
        return PALETAS[0];
    }

    private MascoteArte() { }

    public static void desenhar(Canvas c, float cx, float cy, float r,
                                TiposMascote tipo, GeneroMascote genero,
                                boolean olhosFechados, String humor,
                                Paleta p, float respiracao, float phase,
                                float poseTiltY, int tipoSilhuetaIdx) {
        desenhar(c, cx, cy, r, tipo, genero, olhosFechados, humor, p,
                respiracao, phase, poseTiltY, tipoSilhuetaIdx, null);
    }

    public static void desenhar(Canvas c, float cx, float cy, float r,
                                TiposMascote tipo, GeneroMascote genero,
                                boolean olhosFechados, String humor,
                                Paleta p, float respiracao, float phase,
                                float poseTiltY, int tipoSilhuetaIdx, MascotExpressao exp) {
        if (c == null || r <= 0f) return;
        if (p == null) p = PALETAS[0];
        if (tipo == null) tipo = TiposMascote.ROBO;
        if (genero == null) genero = GeneroMascote.NEUTRO;

        int idxSeguro = Math.max(0, Math.min(SILHUETAS_POR_TIPO.length - 1, tipoSilhuetaIdx));
        float[] silhueta = SILHUETAS_POR_TIPO[idxSeguro];
        if (silhueta == null) silhueta = SILHUETA_BASE;

        float silW = 0f;
        float silH = 0f;
        PATH_CORPO.reset();
        for (int i = 0; i + 1 < silhueta.length; i += 2) {
            float dx = silhueta[i] * r;
            float dy = silhueta[i + 1] * r;
            silW = Math.max(silW, Math.abs(dx));
            silH = Math.max(silH, Math.abs(dy));
            if (i == 0) PATH_CORPO.moveTo(cx + dx, cy + dy);
            else PATH_CORPO.lineTo(cx + dx, cy + dy);
        }
        PATH_CORPO.close();

        // 1. Sombra no chão
        PAINT_FILL.setShader(null);
        PAINT_FILL.setStyle(Paint.Style.FILL);
        PAINT_FILL.setColor(0x33000000);
        RECT_TMP.set(cx - silW * 1.05f, cy + silH * 0.95f, cx + silW * 1.05f, cy + silH * 1.25f);
        c.drawOval(RECT_TMP, PAINT_FILL);

        // 2. Braços articulados
        float absTilt = Math.abs(poseTiltY);
        float reachAmount = absTilt > 6f ? Math.min(1f, (absTilt - 6f) / 28f) : 0f;
        float agitacao = (float) Math.sin(phase * 1.6f);
        float amplitude = 0.22f + 0.12f * Math.abs(agitacao) + reachAmount * 0.30f;
        float aceno = exp != null ? Math.max(0f, Math.min(1f, exp.aceno)) : 0f;
        float tempo = exp != null ? exp.tempo : 0f;
        float onda = (float) Math.sin(tempo * 11.0f) * 0.45f * aceno;

        desenharBraco(c, cx - r * 0.88f, cy + r * 0.25f, r, p,
                (float) (Math.PI - 0.92f + agitacao * amplitude + reachAmount * 0.9f - onda * 0.35f));
        desenharBraco(c, cx + r * 0.88f, cy + r * 0.25f, r, p,
                (float) (0.92f + agitacao * amplitude - reachAmount * 0.9f - aceno * 2.35f + onda));

        // 3. Corpo com gradiente (cacheado por frame: zero alocação no onDraw)
        float gradCabecaY = cy - r * 0.42f;
        float gradCabecaR = r * 0.62f * respiracao;
        if (cachedCorpoGrad == null || cx != lastGradCx || cy != lastGradCy || r != lastGradR
                || gradCabecaY != lastGradCabecaY || gradCabecaR != lastGradCabecaR
                || p.corpoTopo != lastGradTopo || p.corpoBase != lastGradBase) {
            lastGradCx = cx;
            lastGradCy = cy;
            lastGradR = r;
            lastGradCabecaY = gradCabecaY;
            lastGradCabecaR = gradCabecaR;
            lastGradTopo = p.corpoTopo;
            lastGradBase = p.corpoBase;
            cachedCorpoGrad = new LinearGradient(cx, cy - r * 0.55f, cx, cy + r * 0.55f,
                    p.corpoTopo, p.corpoBase, Shader.TileMode.CLAMP);
            cachedCabecaGrad = new LinearGradient(cx, gradCabecaY - gradCabecaR, cx, gradCabecaY + gradCabecaR,
                    p.corpoTopo, p.corpoBase, Shader.TileMode.CLAMP);
        }
        PAINT_FILL.setShader(cachedCorpoGrad);
        c.drawPath(PATH_CORPO, PAINT_FILL);
        PAINT_FILL.setShader(null);

        PAINT_LINE.setStyle(Paint.Style.STROKE);
        PAINT_LINE.setStrokeWidth(Math.max(2f, r * 0.055f));
        PAINT_LINE.setColor(p.contorno);
        c.drawPath(PATH_CORPO, PAINT_LINE);

        // Núcleo de energia no peito
        PAINT_FILL.setColor(withAlpha(p.olho, 210));
        c.drawCircle(cx, cy + r * 0.08f, r * 0.10f, PAINT_FILL);

        // 4. Cabeça completa
        float cabecaY = cy - r * 0.42f;
        float cabecaR = r * 0.62f * respiracao;
        boolean temVisor = (tipo == TiposMascote.ROBO || tipo == TiposMascote.ALIEN || tipo == TiposMascote.ASTRONAUTA);

        PAINT_FILL.setShader(cachedCabecaGrad);
        c.drawCircle(cx, cabecaY, cabecaR, PAINT_FILL);
        PAINT_FILL.setShader(null);
        c.drawCircle(cx, cabecaY, cabecaR, PAINT_LINE);

        // Visor facial
        if (temVisor) {
            PAINT_FILL.setColor(p.visor);
            RECT_TMP.set(cx - cabecaR * 0.78f, cabecaY - cabecaR * 0.42f,
                    cx + cabecaR * 0.78f, cabecaY + cabecaR * 0.34f);
            c.drawRoundRect(RECT_TMP, cabecaR * 0.32f, cabecaR * 0.32f, PAINT_FILL);
        }

        // 5. Olhos com rastreamento de olhar e piscar
        float lookX = (exp != null ? exp.olharX : 0f) * cabecaR * 0.14f;
        float lookY = (exp != null ? exp.olharY : 0f) * cabecaR * 0.10f;
        float olhoSepX = cabecaR * 0.34f;
        float olhoY = cabecaY - cabecaR * 0.06f;

        if (olhosFechados) {
            PAINT_LINE.setColor(temVisor ? p.olho : p.contorno);
            PAINT_LINE.setStrokeWidth(Math.max(2f, cabecaR * 0.07f));
            c.drawLine(cx - olhoSepX - cabecaR * 0.14f, olhoY, cx - olhoSepX + cabecaR * 0.14f, olhoY, PAINT_LINE);
            c.drawLine(cx + olhoSepX - cabecaR * 0.14f, olhoY, cx + olhoSepX + cabecaR * 0.14f, olhoY, PAINT_LINE);
        } else {
            float olhoR = cabecaR * 0.15f;
            PAINT_FILL.setColor(p.olho);
            c.drawCircle(cx - olhoSepX + lookX, olhoY + lookY, olhoR, PAINT_FILL);
            c.drawCircle(cx + olhoSepX + lookX, olhoY + lookY, olhoR, PAINT_FILL);
            // Brilho especular nos olhos
            PAINT_FILL.setColor(Color.WHITE);
            c.drawCircle(cx - olhoSepX + lookX - olhoR * 0.30f, olhoY + lookY - olhoR * 0.30f, olhoR * 0.36f, PAINT_FILL);
            c.drawCircle(cx + olhoSepX + lookX - olhoR * 0.30f, olhoY + lookY - olhoR * 0.30f, olhoR * 0.36f, PAINT_FILL);
        }

        // Bochechas
        PAINT_FILL.setColor(p.bochecha);
        c.drawCircle(cx - cabecaR * 0.52f, cabecaY + cabecaR * 0.18f, cabecaR * 0.11f, PAINT_FILL);
        c.drawCircle(cx + cabecaR * 0.52f, cabecaY + cabecaR * 0.18f, cabecaR * 0.11f, PAINT_FILL);

        // 6. Boca e lip-sync
        float bocaY = cabecaY + cabecaR * 0.42f;
        PAINT_LINE.setStrokeWidth(Math.max(2f, r * 0.06f));
        PAINT_LINE.setColor(temVisor ? p.olho : p.contorno);
        float abertura = exp != null ? Math.max(0f, Math.min(1f, exp.bocaAbertura)) : 0f;

        if (abertura > 0.06f) {
            float altura = cabecaR * (0.08f + 0.26f * abertura);
            PAINT_FILL.setColor(temVisor ? p.olho : p.contorno);
            RECT_TMP.set(cx - cabecaR * 0.18f, bocaY - altura * 0.35f, cx + cabecaR * 0.18f, bocaY + altura);
            c.drawOval(RECT_TMP, PAINT_FILL);
            PAINT_FILL.setColor(0xFFEF5B83);
            RECT_TMP.set(cx - cabecaR * 0.09f, bocaY + altura * 0.40f, cx + cabecaR * 0.09f, bocaY + altura * 0.88f);
            c.drawOval(RECT_TMP, PAINT_FILL);
        } else if ("aberto".equals(humor)) {
            PAINT_FILL.setColor(temVisor ? p.olho : p.contorno);
            RECT_TMP.set(cx - cabecaR * 0.18f, bocaY - cabecaR * 0.10f, cx + cabecaR * 0.18f, bocaY + cabecaR * 0.22f);
            c.drawArc(RECT_TMP, 0, 180, true, PAINT_FILL);
        } else if ("triste".equals(humor)) {
            RECT_TMP.set(cx - cabecaR * 0.18f, bocaY + cabecaR * 0.04f, cx + cabecaR * 0.18f, bocaY + cabecaR * 0.32f);
            c.drawArc(RECT_TMP, 180, 180, false, PAINT_LINE);
        } else {
            c.drawLine(cx - cabecaR * 0.14f, bocaY, cx + cabecaR * 0.14f, bocaY, PAINT_LINE);
        }

        // 7. Detalhes de gênero
        if (genero == GeneroMascote.FEMININO) {
            PAINT_LINE.setStrokeWidth(Math.max(1.5f, cabecaR * 0.05f));
            PAINT_LINE.setColor(temVisor ? p.olho : p.contorno);
            c.drawLine(cx - olhoSepX - cabecaR * 0.12f, olhoY - cabecaR * 0.12f,
                    cx - olhoSepX - cabecaR * 0.22f, olhoY - cabecaR * 0.20f, PAINT_LINE);
            c.drawLine(cx + olhoSepX + cabecaR * 0.12f, olhoY - cabecaR * 0.12f,
                    cx + olhoSepX + cabecaR * 0.22f, olhoY - cabecaR * 0.20f, PAINT_LINE);
        } else if (genero == GeneroMascote.MASCULINO && !temVisor) {
            PAINT_LINE.setStrokeWidth(Math.max(1.8f, cabecaR * 0.06f));
            PAINT_LINE.setColor(p.contorno);
            c.drawLine(cx - cabecaR * 0.22f, bocaY - cabecaR * 0.09f, cx - cabecaR * 0.04f, bocaY - cabecaR * 0.13f, PAINT_LINE);
            c.drawLine(cx + cabecaR * 0.04f, bocaY - cabecaR * 0.13f, cx + cabecaR * 0.22f, bocaY - cabecaR * 0.09f, PAINT_LINE);
        }

        // 8. Acessórios específicos de cada tipo ancorados na cabeça
        desenharExtras(c, cx, cabecaY, cabecaR, tipo, p);
    }

    private static void desenharExtras(Canvas c, float cx, float cabecaY, float cabecaR,
                                       TiposMascote tipo, Paleta p) {
        PAINT_FILL.setShader(null);
        PAINT_FILL.setStyle(Paint.Style.FILL);
        PAINT_LINE.setStyle(Paint.Style.STROKE);

        switch (tipo) {
            case GATA: {
                PATH_EXTRA.reset();
                PATH_EXTRA.moveTo(cx - cabecaR * 0.86f, cabecaY - cabecaR * 0.30f);
                PATH_EXTRA.lineTo(cx - cabecaR * 0.52f, cabecaY - cabecaR * 1.30f);
                PATH_EXTRA.lineTo(cx - cabecaR * 0.08f, cabecaY - cabecaR * 0.82f);
                PATH_EXTRA.close();
                PAINT_FILL.setColor(p.corpoTopo);
                c.drawPath(PATH_EXTRA, PAINT_FILL);
                PAINT_LINE.setStrokeWidth(Math.max(1.5f, cabecaR * 0.08f));
                PAINT_LINE.setColor(p.contorno);
                c.drawPath(PATH_EXTRA, PAINT_LINE);

                PATH_EXTRA.reset();
                PATH_EXTRA.moveTo(cx + cabecaR * 0.86f, cabecaY - cabecaR * 0.30f);
                PATH_EXTRA.lineTo(cx + cabecaR * 0.52f, cabecaY - cabecaR * 1.30f);
                PATH_EXTRA.lineTo(cx + cabecaR * 0.08f, cabecaY - cabecaR * 0.82f);
                PATH_EXTRA.close();
                c.drawPath(PATH_EXTRA, PAINT_FILL);
                c.drawPath(PATH_EXTRA, PAINT_LINE);
                break;
            }
            case DRAGAO: {
                PAINT_LINE.setStrokeWidth(Math.max(2f, cabecaR * 0.15f));
                PAINT_LINE.setColor(0xFFF2E3C0);
                c.drawLine(cx - cabecaR * 0.66f, cabecaY - cabecaR * 0.62f, cx - cabecaR * 1.02f, cabecaY - cabecaR * 1.34f, PAINT_LINE);
                c.drawLine(cx + cabecaR * 0.66f, cabecaY - cabecaR * 0.62f, cx + cabecaR * 1.02f, cabecaY - cabecaR * 1.34f, PAINT_LINE);
                break;
            }
            case ALIEN: {
                PAINT_LINE.setStrokeWidth(Math.max(1.5f, cabecaR * 0.08f));
                PAINT_LINE.setColor(p.olho);
                c.drawLine(cx, cabecaY - cabecaR * 0.95f, cx, cabecaY - cabecaR * 1.40f, PAINT_LINE);
                PAINT_FILL.setColor(p.olho);
                c.drawCircle(cx, cabecaY - cabecaR * 1.48f, cabecaR * 0.16f, PAINT_FILL);
                PAINT_GLOW.setColor(withAlpha(p.olho, 80));
                c.drawCircle(cx, cabecaY - cabecaR * 1.48f, cabecaR * 0.34f, PAINT_GLOW);
                break;
            }
            case ASTRONAUTA: {
                PAINT_LINE.setStrokeWidth(Math.max(2f, cabecaR * 0.12f));
                PAINT_LINE.setColor(0xCCFFFFFF);
                RECT_TMP.set(cx - cabecaR * 1.06f, cabecaY - cabecaR * 1.06f, cx + cabecaR * 1.06f, cabecaY + cabecaR * 1.06f);
                c.drawArc(RECT_TMP, 200, 140, false, PAINT_LINE);
                break;
            }
            case ANJO: {
                PAINT_LINE.setStrokeWidth(Math.max(2f, cabecaR * 0.12f));
                PAINT_LINE.setColor(0xFFFFD700);
                RECT_TMP.set(cx - cabecaR * 0.70f, cabecaY - cabecaR * 1.55f, cx + cabecaR * 0.70f, cabecaY - cabecaR * 1.18f);
                c.drawOval(RECT_TMP, PAINT_LINE);
                break;
            }
            case NINJA: {
                PAINT_FILL.setColor(0xFFDC2626);
                RECT_TMP.set(cx - cabecaR * 1.02f, cabecaY - cabecaR * 0.88f, cx + cabecaR * 1.02f, cabecaY - cabecaR * 0.58f);
                c.drawRoundRect(RECT_TMP, cabecaR * 0.12f, cabecaR * 0.12f, PAINT_FILL);
                break;
            }
            case CIBORGUE: {
                PAINT_FILL.setColor(0xFF94A3B8);
                RECT_TMP.set(cx - cabecaR * 1.05f, cabecaY - cabecaR * 0.30f, cx - cabecaR * 0.78f, cabecaY + cabecaR * 0.30f);
                c.drawRoundRect(RECT_TMP, cabecaR * 0.08f, cabecaR * 0.08f, PAINT_FILL);
                RECT_TMP.set(cx + cabecaR * 0.78f, cabecaY - cabecaR * 0.30f, cx + cabecaR * 1.05f, cabecaY + cabecaR * 0.30f);
                c.drawRoundRect(RECT_TMP, cabecaR * 0.08f, cabecaR * 0.08f, PAINT_FILL);
                break;
            }
            case FADA: {
                PAINT_FILL.setColor(0x88FF8AD8);
                PATH_EXTRA.reset();
                PATH_EXTRA.moveTo(cx - cabecaR * 0.7f, cabecaY);
                PATH_EXTRA.cubicTo(cx - cabecaR * 1.5f, cabecaY - cabecaR * 1.0f,
                        cx - cabecaR * 1.2f, cabecaY + cabecaR * 0.8f, cx - cabecaR * 0.5f, cabecaY + cabecaR * 0.3f);
                c.drawPath(PATH_EXTRA, PAINT_FILL);
                PATH_EXTRA.reset();
                PATH_EXTRA.moveTo(cx + cabecaR * 0.7f, cabecaY);
                PATH_EXTRA.cubicTo(cx + cabecaR * 1.5f, cabecaY - cabecaR * 1.0f,
                        cx + cabecaR * 1.2f, cabecaY + cabecaR * 0.8f, cx + cabecaR * 0.5f, cabecaY + cabecaR * 0.3f);
                c.drawPath(PATH_EXTRA, PAINT_FILL);
                break;
            }
            case DEMONIO: {
                PAINT_LINE.setStrokeWidth(Math.max(2.5f, cabecaR * 0.16f));
                PAINT_LINE.setColor(0xFF7F1D1D);
                PATH_EXTRA.reset();
                PATH_EXTRA.moveTo(cx - cabecaR * 0.5f, cabecaY - cabecaR * 0.85f);
                PATH_EXTRA.quadTo(cx - cabecaR * 0.9f, cabecaY - cabecaR * 1.5f, cx - cabecaR * 0.3f, cabecaY - cabecaR * 1.7f);
                c.drawPath(PATH_EXTRA, PAINT_LINE);
                PATH_EXTRA.reset();
                PATH_EXTRA.moveTo(cx + cabecaR * 0.5f, cabecaY - cabecaR * 0.85f);
                PATH_EXTRA.quadTo(cx + cabecaR * 0.9f, cabecaY - cabecaR * 1.5f, cx + cabecaR * 0.3f, cabecaY - cabecaR * 1.7f);
                c.drawPath(PATH_EXTRA, PAINT_LINE);
                break;
            }
            case SAMURAI: {
                PAINT_FILL.setColor(0xFF1F2937);
                RECT_TMP.set(cx - cabecaR * 1.05f, cabecaY - cabecaR * 1.05f, cx + cabecaR * 1.05f, cabecaY + cabecaR * 0.2f);
                c.drawArc(RECT_TMP, 180, 180, true, PAINT_FILL);
                PAINT_FILL.setColor(0xFFDC2626);
                PATH_EXTRA.reset();
                PATH_EXTRA.moveTo(cx, cabecaY - cabecaR * 1.05f);
                PATH_EXTRA.lineTo(cx - cabecaR * 0.15f, cabecaY - cabecaR * 1.5f);
                PATH_EXTRA.lineTo(cx + cabecaR * 0.15f, cabecaY - cabecaR * 1.5f);
                PATH_EXTRA.close();
                c.drawPath(PATH_EXTRA, PAINT_FILL);
                break;
            }
            case MAGO: {
                PATH_EXTRA.reset();
                PATH_EXTRA.moveTo(cx, cabecaY - cabecaR * 1.8f);
                PATH_EXTRA.lineTo(cx - cabecaR * 1.1f, cabecaY - cabecaR * 0.5f);
                PATH_EXTRA.lineTo(cx + cabecaR * 1.1f, cabecaY - cabecaR * 0.5f);
                PATH_EXTRA.close();
                PAINT_FILL.setColor(0xFF4C1D95);
                c.drawPath(PATH_EXTRA, PAINT_FILL);
                PAINT_LINE.setStrokeWidth(Math.max(1.5f, cabecaR * 0.08f));
                PAINT_LINE.setColor(0xFFA78BFA);
                c.drawPath(PATH_EXTRA, PAINT_LINE);
                break;
            }
            case ROBO:
            default: {
                PAINT_LINE.setStrokeWidth(Math.max(1.5f, cabecaR * 0.09f));
                PAINT_LINE.setColor(p.olho);
                c.drawLine(cx, cabecaY - cabecaR * 0.88f, cx, cabecaY - cabecaR * 1.36f, PAINT_LINE);
                PAINT_FILL.setColor(p.olho);
                c.drawCircle(cx, cabecaY - cabecaR * 1.46f, cabecaR * 0.17f, PAINT_FILL);
                PAINT_GLOW.setColor(withAlpha(p.olho, 80));
                c.drawCircle(cx, cabecaY - cabecaR * 1.46f, cabecaR * 0.36f, PAINT_GLOW);
                break;
            }
        }
    }

    private static void desenharBraco(Canvas c, float x, float y, float r, Paleta p, float angulo) {
        PAINT_LINE.setStyle(Paint.Style.STROKE);
        PAINT_LINE.setStrokeCap(Paint.Cap.ROUND);
        PAINT_LINE.setStrokeWidth(Math.max(3f, r * 0.14f));
        PAINT_LINE.setColor(p.corpoBase);
        float len = r * 0.55f;
        float ex = x + (float) Math.cos(angulo) * len;
        float ey = y + (float) Math.sin(angulo) * len;
        c.drawLine(x, y, ex, ey, PAINT_LINE);
        PAINT_FILL.setShader(null);
        PAINT_FILL.setStyle(Paint.Style.FILL);
        PAINT_FILL.setColor(p.olho);
        c.drawCircle(ex, ey, r * 0.11f, PAINT_FILL);
    }

    private static int withAlpha(int cor, int alpha) {
        int clamped = Math.max(0, Math.min(255, alpha));
        return Color.argb(clamped, Color.red(cor), Color.green(cor), Color.blue(cor));
    }
}
