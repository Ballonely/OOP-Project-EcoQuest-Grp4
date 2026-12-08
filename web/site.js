const playButton = document.getElementById('play');
const status = document.getElementById('status');
const intro = document.getElementById('intro');
const gameSection = document.getElementById('game-section');
const gameDisplay = document.getElementById('game');
const gameState = document.getElementById('game-state');
const gameStatus = document.getElementById('game-status');

const windowObserver = new MutationObserver(() => {
  if (!gameDisplay.querySelector('canvas')) return;
  windowObserver.disconnect();
  gameState.textContent = 'ECOQUEST IS RUNNING';
  gameStatus.hidden = true;
});

playButton.addEventListener('click', async () => {
  playButton.disabled = true;
  status.textContent = 'Starting Java 17 in your browser. The first launch can take a minute…';
  try {
    if (typeof cheerpjInit !== 'function') throw new Error('The browser runtime could not load. Check your connection and refresh.');
    await cheerpjInit({version: 17, javaProperties: ['user.dir=/app']});
    cheerpjCreateDisplay(1250, 780, gameDisplay);
    intro.hidden = true;
    gameSection.hidden = false;
    document.body.classList.add('playing');
    windowObserver.observe(gameDisplay, {childList: true, subtree: true});
    setTimeout(() => {
      if (gameDisplay.querySelector('canvas')) return;
      gameState.textContent = 'STILL STARTING';
      gameStatus.textContent = 'The game window has not opened. Refresh this page and try again; if it stays dark, the browser console may show the startup error.';
    }, 90000);
    await cheerpjRunMain('com.ecoquest.Main', '/app/ecoquest.jar',
      '--web-server', `${location.origin}/ecoquest-api`);
  } catch (error) {
    windowObserver.disconnect();
    document.body.classList.remove('playing');
    gameSection.hidden = true;
    intro.hidden = false;
    playButton.disabled = false;
    status.textContent = `Could not start EcoQuest: ${error?.message || 'unknown error'}`;
  }
});

document.getElementById('fullscreen').addEventListener('click', () => {
  if (document.fullscreenElement) document.exitFullscreen();
  else gameDisplay.requestFullscreen?.();
});
