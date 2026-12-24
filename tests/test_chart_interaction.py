# -*- coding: utf-8 -*-
"""Interacao do ChartCanvas Tkinter: zoom direto na roda e menu Button-3."""
from types import SimpleNamespace

from app.tabs.charts import ChartCanvas


def _candles(n=20):
    out = []
    p = 100.0
    for i in range(n):
        c = p + (1 if i % 2 == 0 else -1) * 0.5
        out.append({"time": str(i), "open": p, "high": max(p, c) + 0.1,
                    "low": min(p, c) - 0.1, "close": c, "volume": 10})
        p = c
    return out


def test_roda_sem_shift_altera_zoom(root_tk):
    cv = ChartCanvas(root_tk, height=220)
    cv.pack(fill="both", expand=True)
    root_tk.update_idletasks()
    cv.set_data(_candles())

    z0 = cv._zoom
    cv._on_wheel(SimpleNamespace(delta=120, x=120))
    assert cv._zoom > z0, "roda para cima deve aproximar (sem Shift)"
    z1 = cv._zoom
    cv._on_wheel(SimpleNamespace(delta=-120, x=120))
    assert cv._zoom < z1, "roda para baixo deve afastar (sem Shift)"
    assert abs(cv._zoom - z0) < 0.01
    cv.destroy()


def test_reset_e_toggle_grid(root_tk):
    cv = ChartCanvas(root_tk, height=220)
    cv.pack(fill="both", expand=True)
    root_tk.update_idletasks()
    cv.set_data(_candles())
    cv._aplicar_zoom(1.5, 150)
    cv._pan_x += 33
    cv._reset_chart_view()
    assert cv._zoom == 1.0 and cv._pan_x == 0.0
    grid = cv._grid
    cv._toggle_grid()
    assert cv._grid is (not grid)
    cv.destroy()


def test_menu_botao_direito_e_construido(root_tk, monkeypatch):
    cv = ChartCanvas(root_tk, height=220)
    cv.pack(fill="both", expand=True)
    root_tk.update_idletasks()
    chamadas = []
    monkeypatch.setattr("tkinter.Menu.tk_popup",
                        lambda self, x, y: chamadas.append((x, y)))
    cv._open_chart_menu(SimpleNamespace(x_root=11, y_root=22))
    assert chamadas == [(11, 22)]
    assert cv._chart_menu is not None
    labels = [cv._chart_menu.entrycget(i, "label")
              for i in range(cv._chart_menu.index("end") + 1)
              if cv._chart_menu.type(i) == "command"]
    joined = " | ".join(labels)
    assert "Zoom" in joined and "Limpar Desenhos" in joined
    cv.destroy()
