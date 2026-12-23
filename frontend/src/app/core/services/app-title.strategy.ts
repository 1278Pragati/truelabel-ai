import { Injectable, inject } from '@angular/core';
import { Title } from '@angular/platform-browser';
import { RouterStateSnapshot, TitleStrategy } from '@angular/router';

@Injectable({
  providedIn: 'root',
})
export class AppTitleStrategy extends TitleStrategy {
  private readonly title = inject(Title);

  override updateTitle(snapshot: RouterStateSnapshot): void {
    const routeTitle = this.buildTitle(snapshot);
    const finalTitle = routeTitle
      ? `${routeTitle} | TrueLabel AI`
      : 'TrueLabel AI | Food Label Transparency';

    this.title.setTitle(finalTitle);

    // Focus management on route change: move focus to main heading
    if (typeof document !== 'undefined') {
      setTimeout(() => {
        const heading = document.querySelector<HTMLElement>('main h1, #main-content h1, h1');
        if (heading) {
          heading.setAttribute('tabindex', '-1');
          heading.focus({ preventScroll: true });
        }
      }, 100);
    }
  }
}
