"""Validação automática: cantos únicos, rosto preso no canto, movimentos suaves,
durações de 3s e ausência de mojibake. Uso: python scripts/validar_cantos_e_tempos.py"""
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
SRC = ROOT / 'android-mascot-app/app/src/main/java/com/seuprojeto/copilot'

def read(rel):
    p = SRC / rel
    return p.read_text(encoding='utf-8', errors='replace') if p.exists() else ''

checks = []

def check(name, ok, detail=''):
    checks.append((name, bool(ok), detail))

avatar = read('MascotAvatarView.kt')
overlay = read('MascotOverlayService.kt')
renderer = read('NextGenSilhouetteRenderer.kt')
motion = read('SmoothMascotMotionController.kt')
interaction = read('MascotInteractionController.kt')
presence = read('MascotPresenceController.kt')
bubble = read('MascotBubbleView.kt')
visual = read('MascotVisualEngine.kt')
hud = read('MascotReactionHudView.kt')

all_src = '\n'.join(p.read_text(encoding='utf-8', errors='replace') for p in SRC.rglob('*.kt'))

# 1. Um único modo de rosto escondido
check('Um único modo de rosto nos cantos',
      'modoApenasRostoEscondido' not in all_src and 'desenharApenasCabecaERosto' not in all_src,
      'modoApenasRostoEscondido/desenharApenasCabecaERosto ainda presentes')
check('Renderização minimalista dos 4 cantos ativa',
      'minimalMode' in avatar and 'minimalCorner' in avatar and 'drawMinimalFace' in avatar)

# 2. Rosto preso no canto (sem passeio automático)
for fn in ('darUmPasseio', 'wakeUpAndRoam', 'flyToAndTouch'):
    m = re.search(r'(?:private\s+)?fun ' + fn + r'\([^)]*\)[^{]*\{', overlay)
    body = overlay[m.end():m.end() + 260] if m else ''
    check(fn + ' bloqueado quando minimizado', 'if (minimized)' in body,
          'sem guarda minimized()')

# 3. Dono único do movimento da janela
check('Sem SpringAnimation em InteractionController',
      'import androidx.dynamicanimation' not in interaction,
      'ainda há import de animação paralela')
check('Sem SpringAnimation de posição em PresenceController',
      'onMoverSuave(targetEdgeX' in presence and 'onMoverSuave(pullInsideX' in presence)

# 4. Curva humana e subpixel
check('Curva suave (smootherstep/quintic)',
      't * t * t * (t * (t * 6f - 15f) + 10f)' in motion or 'interpolacaoQuinticHumana' in motion)
check('Duração proporcional à distância (ritmo humano)',
      'coerceIn(800f, 2_400f)' in motion or 'calcularDuracaoTrajetoHumano' in motion)
check('Movimento subpixel via translation da view',
      'overlayView.translationX = posAtualX - novoX' in motion
      or 'overlayView.translationX = posAtualX - layoutParams.x' in motion)

# 5. Durações unificadas em 3 segundos
check('Bolha: 3s no total (3000 - 350 + 350)',
      'duracaoVisivelMs = 3_000L' in bubble and 'duracaoFadeSaidaMs = 350L' in bubble
      and 'duracaoVisivelMs - duracaoFadeSaidaMs' in bubble)
check('Emoji: animação 2650ms + remoção 3000ms',
      '2_650L' in visual and '3_000L' in visual)
check('Partículas HUD: 3s a 60 FPS', '255f / 180f' in hud)
check('Janela do emoji expandida por 3s', '}, 3_000L)' in overlay)

# 6. Sem mojibake
mojibake = re.findall(r'Ã[\u0080-\u00FF\u00A0]|â€[\u0080-\u00FF]?|ðŸ[\u0080-\u00FF]{2}|âœ[\u0080-\u00FF]', all_src)
check('Sem mojibake em thoughts/emojis', not mojibake, f'{len(mojibake)} sequências')

print('=' * 62)
print('VALIDAÇÃO DE CANTOS / MOVIMENTO / DURAÇÕES')
print('=' * 62)
for name, ok, detail in checks:
    print(('[OK]    ' if ok else '[FALHA] ') + name + ((' :: ' + detail) if detail and not ok else ''))
ok = sum(1 for _, good, _ in checks if good)
print('-' * 62)
print(f'RESULTADO: {ok}/{len(checks)} OK')
sys.exit(0 if ok == len(checks) else 1)
