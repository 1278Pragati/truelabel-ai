import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';

@Component({
  selector: 'app-not-found',
  standalone: true,
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <main class="flex min-h-screen flex-col items-center justify-center bg-gray-50 px-4 text-center dark:bg-slate-900 transition-colors duration-200">
      <p class="text-base font-semibold text-primary-600 dark:text-primary-400">404</p>
      <h1 class="mt-2 text-3xl font-bold tracking-tight text-gray-900 sm:text-5xl dark:text-white">Page not found</h1>
      <p class="mt-4 text-base text-gray-500 dark:text-slate-400 max-w-md">
        Sorry, we couldn’t find the page you’re looking for.
      </p>
      <div class="mt-6">
        <a
          routerLink="/scan"
          class="inline-flex items-center justify-center rounded-lg bg-primary-600 px-4 py-2.5 text-sm font-semibold text-white shadow-xs hover:bg-primary-700 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary-600 dark:bg-primary-500 dark:hover:bg-primary-600"
        >
          Return to Scan
        </a>
      </div>
    </main>
  `,
})
export class NotFoundComponent {}
