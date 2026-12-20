# MCP Server (Antigravity & Gemini)

**Agenda** include un server [Model Context Protocol (MCP)](https://modelcontextprotocol.io/) **read-only**, fără dependențe externe, cu două moduri de conectare:

1. **Remote (Vercel / Streamable HTTP)** — `https://<proiect>.vercel.app/api/mcp` (sau aliasul scurt `/mcp`)
2. **Local (stdio)** — `npm run mcp` (folosește direct `api/sime.js`, fără Vercel)

Ambele moduri partajează același nucleu (`lib/mcp-core.js`) cu cache în memorie (3 min pentru snapshot, 5 min pentru detaliile lecțiilor) și deduplicare pentru cereri simultane.

---

## 1. Configurare pe Vercel (recomandat pentru Gemini & Antigravity)

Generează o cheie secretă:

```bash
node -e "console.log(require('crypto').randomBytes(32).toString('base64url'))"
```

Adaugă în **Vercel → Project Settings → Environment Variables**:

| Variabilă | Obligatorie | Descriere |
|---|---|---|
| `MCP_API_KEY` | Da (pt. credențiale din env) | Token secret trimis ca `Authorization: Bearer <MCP_API_KEY>` |
| `SIME_USERNAME` | Da | Nume utilizator `agenda.sime.md` |
| `SIME_PASSWORD` | Da | Parolă `agenda.sime.md` |
| `SIME_USER_TYPE` | Nu | `2` = Elev (implicit), `1` = Părinte |
| `SIME_STUDENT_ID` | Nu | ID elev implicit (conturi de părinte cu mai mulți copii) |

> **Securitate (fail-closed):** dacă `MCP_API_KEY` nu este setat, serverul **refuză** să folosească `SIME_USERNAME` / `SIME_PASSWORD` din environment. Fără `MCP_API_KEY`, singura opțiune permisă este trimiterea per-cerere a headerelor `X-Sime-Username` și `X-Sime-Password` (util pentru instanțe partajate). Când `MCP_API_KEY` este setat, toate cererile au nevoie de un token valid (`timingSafeEqual`).

URL-ul serverului MCP va fi:

- `https://<proiect>.vercel.app/api/mcp`
- `https://<proiect>.vercel.app/mcp` (rewrite din `vercel.json`)

---

## 2. Conectare în Antigravity

În fișierul de configurare MCP (`mcp_config.json`), variantă **remote (Vercel)**:

```json
{
  "mcpServers": {
    "agenda-sime": {
      "serverUrl": "https://<proiect>.vercel.app/api/mcp",
      "headers": {
        "Authorization": "Bearer <MCP_API_KEY>"
      }
    }
  }
}
```

Alternativ, variantă **locală (stdio)**:

```json
{
  "mcpServers": {
    "agenda-sime": {
      "command": "node",
      "args": ["C:/Users/user/Documents/GitHub/SIME UI/mcp/stdio.js"],
      "env": {
        "SIME_USERNAME": "<username>",
        "SIME_PASSWORD": "<password>",
        "SIME_USER_TYPE": "2"
      }
    }
  }
}
```

---

## 3. Conectare în Gemini (Gemini CLI & conectori HTTP)

În `~/.gemini/settings.json` (Gemini CLI):

```json
{
  "mcpServers": {
    "agenda-sime": {
      "httpUrl": "https://<proiect>.vercel.app/api/mcp",
      "headers": {
        "Authorization": "Bearer <MCP_API_KEY>"
      }
    }
  }
}
```

Pentru clienți remote care folosesc doar URL + Bearer token, folosește exact:

- **URL:** `https://<proiect>.vercel.app/api/mcp`
- **Transport:** Streamable HTTP (stateless JSON-RPC 2.0 via `POST`)
- **Auth:** `Authorization: Bearer <MCP_API_KEY>` (sau `X-Api-Key: <MCP_API_KEY>`)

> **Mod multi-utilizator (fără credențiale pe server):** poți lăsa env vars goale și trimite headerele `X-Sime-Username`, `X-Sime-Password`, opțional `X-Sime-User-Type` (`1`/`2`) și `X-Sime-Student-Id`.

### Gemini Web (`gemini.google.com`) — OAuth 2.1 + PKCE

Endpoint-ul suportă și **OAuth 2.1 stateless + PKCE (S256)** derivat cu HMAC-SHA256 din `MCP_API_KEY` (zero variabile de mediu noi; rotirea `MCP_API_KEY` revocă toate token-urile emise):

- `/.well-known/oauth-protected-resource/api/mcp` (RFC 9728)
- `/.well-known/oauth-authorization-server` (RFC 8414)
- `/oauth/register` (RFC 7591 Dynamic Client Registration)
- `/oauth/authorize` & `/oauth/token` (Authorization Code + PKCE `S256`, `refresh_token`)

În **Gemini Web → Personalizează → Conectori → Creează o aplicație personalizată**, introdu `https://<proiect>.vercel.app/api/mcp`, lasă **Cod de client / Secret** goale (auto-discovery + DCR), apoi introdu `MCP_API_KEY` în ecranul de autorizare.

---

## 4. Tool-uri și resurse expuse

### Tool-uri (11, toate `readOnlyHint: true`)

| Tool | Ce returnează |
|---|---|
| `get_overview` | Rezumat complet zilnic: profil, prezență, medie generală, orarul de azi + următoarea zi de școală, teme active, ultimele note, înlocuiri, ultimele 5 mesaje |
| `get_schedule` | Orarul din calendarul anual (`date` ex. `today`/`tomorrow`/`YYYY-MM-DD`, `startDate`/`endDate`, `weekOffset`, `subject`, `onlyWithHomework`, `onlyWithGrades`) |
| `get_lesson_detail` | Detalii complete ale unei lecții: subiect/temă, mesaj profesor, evaluare, temă completă + termene, marcaj sumativă/teză, link online |
| `get_grades` | Note pe semestre, calificative, teze, medii live (trunchiate la 2 zecimale) și oficiale, medie generală |
| `simulate_grades` | Simulator „what-if” pe disciplină (cu teză sau fără) + calculul notei minime (sau nr. de 10) pentru `targetAverage` |
| `get_homework` | Teme combinate și deduplicate din dashboard și din orar |
| `get_absences` | Procent prezență, totaluri cumulative, sumar pe disciplină și absențe zilnice (filtrare, sortare, grupare pe zile) |
| `get_messages` | Mesaje de la profesori, filtrabile după disciplină, profesor sau text |
| `get_profile_and_teachers` | Profil elev, date școală, lista profesorilor pe discipline, înlocuiri și lista copiilor |
| `search_agenda` | Căutare fără diacritice în orar, teme, note, mesaje, absențe și profesori |
| `list_students` | Lista elevilor disponibili (conturi de părinte) |

Toate tool-urile acceptă opțional `studentId` și `forceRefresh: true`. URL-urile interne SIME cu ID de sesiune (`detailUrl`) și parolele nu sunt expuse niciodată în răspunsuri sau erori.

### Resurse (6)

`agenda://overview`, `agenda://profile`, `agenda://grades`, `agenda://homework`, `agenda://absences`, `agenda://messages`.

---

## 5. Teste locale

```bash
node --test
```

Testele folosesc date mock (zero cereri reale către `agenda.sime.md`) și verifică autentificarea fail-closed, protocolul JSON-RPC/HTTP, toate tool-urile, resursele, cache-ul, redacția URL-urilor de sesiune și framing-ul stdio.
