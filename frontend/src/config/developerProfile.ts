export interface DeveloperChannel {
  id: string;
  label: string;
  value: string;
  href: string;
}

export const DEVELOPER_PROFILE = {
  fullName: "Henrique de Carvalho",
  username: "apolopanda500",
  role: "Desenvolvedor Principal · Engenharia Quantitativa & Sistemas",
  email: "rickjax1234@gmail.com",
  phoneRaw: "21983158911",
  phoneFormatted: "(21) 98315-8911",
  location: "Rio de Janeiro, RJ — Brasil",
  copyright: "© 2026 Henrique de Carvalho (@apolopanda500) · XAU AI PRO",
  channels: [
    {
      id: "github_profile",
      label: "GitHub Oficial",
      value: "@apolopanda500",
      href: "https://github.com/apolopanda500",
    },
    {
      id: "repo_app",
      label: "Repositorio Principal",
      value: "apolopanda500/XAU_AI_PRO",
      href: "https://github.com/apolopanda500/XAU_AI_PRO",
    },
    {
      id: "releases",
      label: "Downloads & Releases",
      value: "Versoes Assinadas",
      href: "https://github.com/apolopanda500/XAU_AI_PRO/releases",
    },
    {
      id: "portal",
      label: "Portal Web Oficial",
      value: "XAU AI PRO",
      href: "https://apolopanda500.github.io/XAU_AI_PRO/",
    },
    {
      id: "email",
      label: "E-mail Tecnico",
      value: "rickjax1234@gmail.com",
      href: "mailto:rickjax1234@gmail.com",
    },
    {
      id: "phone",
      label: "Contato Direto",
      value: "(21) 98315-8911",
      href: "tel:+5521983158911",
    },
  ] as DeveloperChannel[],
} as const;
