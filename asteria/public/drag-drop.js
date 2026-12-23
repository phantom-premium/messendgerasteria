'use strict';
/* Отправка файлов перетаскиванием в открытый чат (компьютер).
   Фото/видео открывают обычное окно отправки с подписью, остальное уходит сразу файлом. */
(() => {
  const zone = document.createElement('div');
  zone.className = 'drop-zone hidden';
  zone.innerHTML = '<span>Отпустите, чтобы отправить</span>';
  document.body.appendChild(zone);
  let timer = 0;
  const hide = () => { clearTimeout(timer); zone.classList.add('hidden'); };
  const hasFiles = (e) => Array.from(e.dataTransfer?.types || []).includes('Files');
  // Писать можно: чат открыт, поле ввода доступно, поверх нет другого окна.
  const canSend = () => state.activeConvId
    && document.getElementById('composer').offsetParent !== null
    && !document.querySelector('.modal:not(.hidden)');

  window.addEventListener('dragover', (e) => {
    if (!hasFiles(e)) return;
    e.preventDefault(); // иначе браузер откроет файл вместо приложения
    const panel = document.getElementById('chatPanel');
    const r = panel.getBoundingClientRect();
    const over = canSend() && e.clientX >= r.left && e.clientX <= r.right && e.clientY >= r.top && e.clientY <= r.bottom;
    e.dataTransfer.dropEffect = over ? 'copy' : 'none';
    if (!over) { hide(); return; }
    Object.assign(zone.style, { left: `${r.left}px`, top: `${r.top}px`, width: `${r.width}px`, height: `${r.height}px` });
    zone.classList.remove('hidden');
    clearTimeout(timer);
    timer = setTimeout(hide, 200); // dragover приходит постоянно; замолчал — курсор ушёл
  });

  window.addEventListener('drop', (e) => {
    if (!hasFiles(e)) return;
    e.preventDefault();
    const ready = !zone.classList.contains('hidden');
    hide();
    if (!ready || !canSend()) return;
    // папки отправить нельзя — отсеиваем
    const items = Array.from(e.dataTransfer.items || []).filter((i) => i.kind === 'file');
    const all = items.filter((i) => !i.webkitGetAsEntry?.()?.isDirectory).map((i) => i.getAsFile()).filter(Boolean);
    if (all.length < items.length) showToast('Папки отправить нельзя');
    const media = all.filter((f) => mediaKindOf(f));
    const other = all.filter((f) => !mediaKindOf(f));
    if (other.length > 10) showToast('Можно отправить не больше 10 файлов за раз');
    other.slice(0, 10).forEach((f) => {
      const type = f.type.startsWith('audio/') ? 'music' : 'file';
      sendFileWithPending(f, type, type, '');
    });
    if (media.length) openPickedMedia(media);
  });
})();
