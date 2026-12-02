import { describe, expect, it } from 'vitest';
import entrada from '../main?raw';

/*
  CAMADA DE LEITURA MÓVEL — TRAVA DE IMPORTAÇÃO E ENCAIXE (25/11/2026)
  ===================================================================
  MEDIDO: `frontend/src/theme/mobile-readability.css` existia desde 22/11 com
  432 linhas de regras para celular vertical, mas NENHUM modulo o importava.
  Ou seja: a folha estava morta e o operador via tabelas largas, cortadas e
  com rolagem presa — exatamente o que ele relatou.

  `jsdom` nao calcula layout, entao o teste NAO finge medir pixel. Ele trava
  as duas coisas que produzem o comportamento: (1) a folha e importada DEPOIS
  de todos os temas; (2) as regras que neutralizam `min-width: 760px` e o
  scroll aninhado existem na folha. O teste de comportamento do seletor de
  ativos esta em `SeletorModelo.ativos.test.tsx`.
*/
async function lerCss(nome: string): Promise<string> {
  // @ts-expect-error `node:fs` nao tem tipagem neste projeto (sem @types/node)
  const { readFileSync } = await import('node:fs');
  // @ts-expect-error `node:url` nao tem tipagem neste projeto (sem @types/node)
  const { fileURLToPath } = await import('node:url');
  const aqui = fileURLToPath(import.meta.url).replace(/\\/g, '/');
  const pasta = aqui.slice(0, aqui.lastIndexOf('/'));
  return String(readFileSync(`${pasta}/${nome}`, 'utf-8'));
}

describe('camada de leitura movel esta ligada e nao deixa tabela estourar', () => {
  it('PROVA: main importa mobile-readability.css DEPOIS de reading_modes.css', () => {
    const iLeitura = entrada.indexOf("import './theme/reading_modes.css'");
    const iMovel = entrada.indexOf("import './theme/mobile-readability.css'");
    expect(iLeitura).toBeGreaterThan(-1);
    expect(iMovel).toBeGreaterThan(iLeitura);
  });

  it('PROVA: a folha carregada tem as regras de encaixe do Historico', async () => {
    const css = await lerCss('mobile-readability.css');
    expect(css.length).toBeGreaterThan(1000);
    expect(css).toContain('.acum-table-card table');
    expect(css).toMatch(/min-width:\s*0\s*!important/);
    expect(css).toMatch(/overflow-x:\s*visible\s*!important/);
    expect(css).toContain('.history-grid .hist-resumo-grade');
  });

  it('PROVA NEGATIVA: o piso de 760px do desktop e neutralizado no celular', async () => {
    /*
      `history.css` mantem `min-width: 760px` no desktop — apagar a regra
      quebraria a leitura em PC. O que nao pode acontecer e ela valer no
      celular. A trava procura a neutralizacao explicita com `!important`,
      nao uma copia da regra antiga (AGENTS.md 6).
    */
    const desktop = await lerCss('history.css');
    const movel = await lerCss('mobile-readability.css');
    expect(desktop).toMatch(/\.acum-table-card table\s*\{[^}]*min-width:\s*760px/s);
    expect(movel).toMatch(/\.acum-table-card table,[\s\S]*?min-width:\s*0\s*!important/);
  });

  it('PROVA: cada celula da tabela de conexoes tem rotulo no DOM real', async () => {
    const fonte = await lerCss('../components/ConnectionSettings.tsx');
    const inicio = fonte.indexOf('className="tbl compact-table tabela-conexoes"');
    expect(inicio).toBeGreaterThan(-1);
    const tabela = fonte.slice(inicio, fonte.indexOf('</table>', inicio));
    for (const rotulo of ['Conexão', 'Corretora', 'Mercado', 'Estado', 'Ações']) {
      expect(tabela).toContain(`data-label="${rotulo}"`);
    }
    // o CSS le o atributo; nao existe rotulo duplicado em folha de estilo
    expect(await lerCss('mobile-readability.css')).toContain('attr(data-label)');
  });

  it('PROVA NEGATIVA: os pisos de 800px e 22rem nao valem no celular', async () => {
    const global = await lerCss('global.css');
    const movel = await lerCss('mobile-readability.css');
    expect(global).toMatch(/\.compact-table\s*\{[^}]*min-width:\s*800px/s);
    expect(global).toMatch(/\.tabela-conexoes td:last-child\s*\{[^}]*min-width:\s*22rem/s);
    const bloco = movel.slice(movel.indexOf('.app-shell .content .table-scroll .tabela-conexoes'));
    expect(bloco).toMatch(/min-width:\s*0\s*!important/);
    expect(bloco).toMatch(/display:\s*block\s*!important/);
    // o scroll aninhado e neutralizado no mesmo media query (regra compartilhada)
    expect(movel).toMatch(/\.table-scroll,[\s\S]*?overflow-x:\s*visible\s*!important/);
  });
});
