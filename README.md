# Zenith Riot

An original 3D tag-team arena fighter that runs in the browser, with couch versus and online rooms.

## Run it on your computer

Needs [Node.js](https://nodejs.org) 20 or newer.

    npm install
    npm start

Then open http://localhost:3000.

## Put it online with Render

1. Sign in at https://dashboard.render.com with GitHub.
2. Choose **New**, then **Blueprint**, and pick this repository. Render reads `render.yaml` and fills in the rest.
3. When the deploy finishes, open the address Render gives you and choose **Online versus**.

On the free plan the server sleeps when nobody has used it for a while, so the first visit can take about a minute.

## How online play works

- One player makes a room and shares its five-digit code or invite link.
- Both devices run the same fight in step. Only button presses travel between them, through `server.js`.
- Button presses are sent from a background thread, so a busy screen on one device does not freeze the other.
- Input delay adjusts itself to the connection, and whoever is ahead eases off slightly so nobody has to stop and wait.
- Once a second the two devices compare notes. If they disagree, the host's fight is sent across and the other side catches up.
- Both players need the same version of the game. Raise `GV` in `public/index.html` whenever a change affects how fights play out.

## What is where

| Path | What it is |
|---|---|
| `server.js` | Serves the game and runs the rooms |
| `public/index.html` | The whole game |
| `public/models/` | Fighter models |
| `android/` | Source of the Android app that wraps the game |
| `test/` | Server tests, run with `npm test` |

## Credits

- [three.js](https://threejs.org), MIT licence
- [ws](https://github.com/websockets/ws), MIT licence
- Fighter bodies start from the MakeHuman base mesh, CC0
- Bowlby One and Rubik fonts, SIL Open Font Licence, included in `public/fonts`
