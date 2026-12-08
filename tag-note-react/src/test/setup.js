import '@testing-library/jest-dom/vitest';

// jsdom does not provide the browser top layer in every supported release.
// Keep these shims limited to open state; focus behavior is asserted by feature tests.
if (!HTMLDialogElement.prototype.showModal) {
  HTMLDialogElement.prototype.showModal = function () { this.setAttribute('open', ''); };
}
if (!HTMLDialogElement.prototype.close) {
  HTMLDialogElement.prototype.close = function () { this.removeAttribute('open'); };
}
