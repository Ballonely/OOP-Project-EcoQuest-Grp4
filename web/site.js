const playButton = document.getElementById('play');
const status = document.getElementById('status');
const intro = document.getElementById('intro');
const gameSection = document.getElementById('game-section');
const gameDisplay = document.getElementById('game');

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
    await cheerpjRunMain('com.ecoquest.Main', '/app/ecoquest.jar',
      '--web-server', `${location.origin}/ecoquest-api`);
  } catch (error) {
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
