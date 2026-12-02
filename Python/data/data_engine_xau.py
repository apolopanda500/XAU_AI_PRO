import os
from pathlib import Path

import pandas as pd


def _abrir_dataset(caminho):
    """Abre o dataset em modo binario, aceitando .csv e .csv.gz.

    Higiene de disco (11/11/2026): o dataset diario chegou a 140 MB em .csv e
    foi arquivado em .gz. Sem esta abertura, o arquivo comprimido seria lido
    como binario e o parser devolveria lixo em vez de recusar.
    """
    import gzip

    if str(caminho).lower().endswith(".gz"):
        return gzip.open(caminho, "rb")
    return open(caminho, "rb")


class DataEngineXAU:
    def __init__(self, dataset_path: str | Path | None = None):
        if dataset_path is not None:
            self.dataset = Path(dataset_path).expanduser()
        else:
            try:
                from mt5_bridge import get_mt5_data_path

                default_dataset = get_mt5_data_path() / "dataset.csv"
            except ImportError:
                default_dataset = Path.cwd() / "MQL5" / "Files" / "Data" / "dataset.csv"
            self.dataset = Path(os.getenv("XAU_AI_PRO_DATASET", default_dataset)).expanduser()

        self.df: pd.DataFrame | None = None
        # Higiene de tempo (01/12/2026): quantas linhas foram recusadas por
        # Time fora da janela plausivel. Fica medivel em vez de silencioso.
        self.linhas_tempo_invalido = 0

    def exists(self):
        return self.dataset.exists()

    def load(self):
        if not self.exists():
            raise FileNotFoundError(f"Arquivo não encontrado: {self.dataset}")

        columns = [
            "Time",
            "Symbol",
            "Open",
            "High",
            "Low",
            "Close",
            "Volume",
            "Spread",
            "ATR",
            "ADX",
            "RSI",
            "KCI_VD",
            "KCI_MAIN",
            "KDI_PLUS",
            "KDI_MINUS",
        ]

        with _abrir_dataset(self.dataset) as f:
            content = f.read()

        # Opcao B (ETAPA 15.2.2): detectar encoding via BOM (robustez do consumidor).
        # O produtor (DataLogger.mqh) agora grava FILE_UNICODE explicito (UTF-16 LE + BOM),
        # mas toleramos legado ANSI/UTF-8 para nao quebrar parsers antigos.
        import io
        if content[:2] in (b'\xff\xfe', b'\xfe\xff'):
            enc = "utf-16"
            # Se houver numero impar de bytes (exceto BOM), remove o ultimo
            if len(content) % 2 != 0:
                content = content[:-1]
        elif content[:3] == b'\xef\xbb\xbf':
            enc = "utf-8-sig"
        else:
            enc = "cp1252"  # fallback ANSI (legado)

        self.df = pd.read_csv(
            io.BytesIO(content),
            encoding=enc,
            sep=",",
            header=None,
            names=columns,
            skip_blank_lines=True,
            on_bad_lines="skip",
            engine="python",
        )

        # remove cabeçalho duplicado
        self.df = self.df[self.df["Time"] != "Time"]

        # remover linhas com símbolo vazio
        self.df = self.df[self.df["Symbol"].astype(str).str.strip() != ""]

        # ETAPA 15.3 / P1.49 (01/11/2026): a limpeza nao pode ser uma lista de
        # ativos. MEDIDO: `symbol_aliases` tem 9 nomes e era usada como FILTRO,
        # portanto 9 dos 16 ativos operados (USDCHF, USDSEK, USDCZK, USDCNH,
        # USDCLP, USDCOP, USDBRL, USDRUB, USDSGD) eram descartados em silencio
        # no carregamento: sobreviveram 700 000 de 1 494 248 linhas.
        # O defeito que a lista resolvia (precos sem cabecalho virando Symbol,
        # tipo '69.136' ou '1.37933') resolve-se pela FORMA do campo, nao pelo
        # nome do ativo.
        try:
            from mt5_bridge import simbolo_plausivel
            self.df = self.df[self.df["Symbol"].astype(str).map(simbolo_plausivel)]
        except Exception:
            pass  # fallback: mantem linhas atuais se mt5_bridge indisponivel

        # converter data

        self.df["Time"] = pd.to_datetime(self.df["Time"], errors="coerce")

        # Higiene de tempo (MEDIDO 01/12/2026 no dataset.csv vivo): a escrita do
        # dataset no terminal nao tem trava entre as 13 instancias do EA, e
        # linhas truncadas aparecem intercaladas com as boas. As amostras
        # cruas foram: "9.16 04:25:00,USDSEK,..." e ".16 04:30:00,USDCNH,...".
        # pd.to_datetime ACEITA esses restos e devolve o ano 0000, portanto a
        # linha nao vira NaT e passa por todos os filtros de linha abaixo.
        # Ordenada, ela cai ANTES de toda a serie real e envenena o alvo.
        # Ano fora de [2000, hoje+1 dia] e linha corrompida, nunca historico.
        limite_baixo = pd.Timestamp("2000-01-01")
        limite_alto = pd.Timestamp.now() + pd.Timedelta(days=1)
        tempo_ok = self.df["Time"].between(limite_baixo, limite_alto)
        self.linhas_tempo_invalido = int((~tempo_ok).sum())
        if self.linhas_tempo_invalido:
            print(
                f"[DATA] {self.dataset.name}: {self.linhas_tempo_invalido} linha(s) "
                f"recusada(s) por Time fora de {limite_baixo.date()}..{limite_alto.date()} "
                "(escrita truncada, nao historico)"
            )
            self.df = self.df[tempo_ok]

        numeric = [
            "Open",
            "High",
            "Low",
            "Close",
            "Volume",
            "Spread",
            "ATR",
            "ADX",
            "RSI",
            "KCI_VD",
            "KCI_MAIN",
            "KDI_PLUS",
            "KDI_MINUS",
        ]

        for col in numeric:
            self.df[col] = pd.to_numeric(self.df[col], errors="coerce")

        # remover dados inválidos (apenas colunas essenciais; KCI pode
        # estar ausente em datasets antigos, entao preenchemos com 0.0)
        core = [
            "Open", "High", "Low", "Close", "Volume",
            "Spread", "ATR", "ADX", "RSI",
        ]
        self.df.dropna(subset=core, inplace=True)

        for kci in ("KCI_VD", "KCI_MAIN", "KDI_PLUS", "KDI_MINUS"):
            if kci not in self.df.columns:
                self.df[kci] = 0.0
            self.df[kci] = pd.to_numeric(self.df[kci], errors="coerce").fillna(0.0)

        self.df = self.df[self.df["Open"].notna() & (self.df["Open"] > 0)]

        self.df.reset_index(drop=True, inplace=True)

        return self.df

    def rows(self):
        if self.df is None:
            return 0

        return len(self.df)

    def columns(self):
        if self.df is None:
            return []

        return list(self.df.columns)

    def summary(self):
        if self.df is None:
            return None

        return self.df.describe()
