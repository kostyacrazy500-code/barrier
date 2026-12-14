document.querySelectorAll("[data-copy]").forEach((button) => {
  button.addEventListener("click", async () => {
    const target = document.querySelector(button.dataset.copy);
    if (!target) return;
    const text = target.textContent.trim();
    try {
      await navigator.clipboard.writeText(text);
    } catch {
      const range = document.createRange();
      range.selectNodeContents(target);
      const selection = window.getSelection();
      selection.removeAllRanges();
      selection.addRange(range);
      return;
    }
    const original = button.textContent;
    button.textContent = "Скопировано";
    button.classList.add("done");
    window.setTimeout(() => {
      button.textContent = original;
      button.classList.remove("done");
    }, 1800);
  });
});
