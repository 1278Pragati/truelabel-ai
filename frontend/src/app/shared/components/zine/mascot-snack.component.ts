import { ChangeDetectionStrategy, Component, input } from '@angular/core';

@Component({
  selector: 'app-mascot-snack',
  standalone: true,
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <!-- Original Japanese pop-magazine food detective mascot (Label-Kun) -->
    <svg
      viewBox="0 0 220 220"
      class="w-full h-full select-none drop-shadow-[4px_4px_0_#21162B]"
      [attr.aria-label]="label()"
      role="img"
    >
      <!-- Comic starburst backdrop -->
      <polygon
        points="110,8 128,42 166,24 162,62 202,68 178,98 210,126 172,138 184,178 144,168 130,208 106,178 72,204 70,164 30,170 48,134 12,118 46,94 26,56 68,62 72,22 100,48"
        [attr.fill]="bgColor()"
        stroke="#21162B"
        stroke-width="4"
        stroke-linejoin="round"
      />

      <!-- Cute chubby onigiri / snack-tag character body -->
      <path
        d="M58 156 Q62 78 110 56 Q158 78 162 156 Q162 174 110 174 Q58 174 58 156 Z"
        fill="#FFF5DC"
        stroke="#21162B"
        stroke-width="5"
        stroke-linejoin="round"
      />

      <!-- Seaweed / editorial collar band -->
      <path
        d="M78 172 L78 138 Q110 132 142 138 L142 172 Q110 176 78 172 Z"
        fill="#21162B"
      />
      <rect x="92" y="146" width="36" height="16" rx="2" fill="#FFE58A" />
      <text
        x="110"
        y="158"
        text-anchor="middle"
        fill="#21162B"
        font-family="DM Mono, monospace"
        font-size="9"
        font-weight="700"
      >
        100%
      </text>

      <!-- Rosy anime cheeks -->
      <ellipse cx="82" cy="118" rx="9" ry="5.5" fill="#FF557C" opacity="0.65" />
      <ellipse cx="138" cy="118" rx="9" ry="5.5" fill="#FF557C" opacity="0.65" />

      <!-- Expressive anime eyes -->
      <ellipse cx="92" cy="105" rx="6" ry="8" fill="#21162B" />
      <circle cx="94" cy="102" r="2.4" fill="#FFFDF5" />
      <ellipse cx="128" cy="105" rx="6" ry="8" fill="#21162B" />
      <circle cx="130" cy="102" r="2.4" fill="#FFFDF5" />

      <!-- Happy cat-like smile -->
      <path
        d="M102 117 Q106 123 110 117 Q114 123 118 117"
        fill="none"
        stroke="#21162B"
        stroke-width="3.5"
        stroke-linecap="round"
      />

      <!-- Little beret / detective cap tilted playfully -->
      <path
        d="M68 78 Q92 44 134 52 Q154 58 148 76 Q108 66 68 78 Z"
        fill="#8528E8"
        stroke="#21162B"
        stroke-width="4.5"
        stroke-linejoin="round"
      />
      <circle cx="116" cy="48" r="7" fill="#FF873D" stroke="#21162B" stroke-width="3.5" />

      <!-- Magnifying glass held on the right -->
      <line x1="160" y1="126" x2="184" y2="154" stroke="#21162B" stroke-width="9" stroke-linecap="round" />
      <line x1="160" y1="126" x2="184" y2="154" stroke="#FF873D" stroke-width="4" stroke-linecap="round" />
      <circle cx="152" cy="112" r="20" fill="#54DCE0" fill-opacity="0.72" stroke="#21162B" stroke-width="5" />
      <path d="M142 104 Q148 98 156 101" fill="none" stroke="#FFFDF5" stroke-width="3.5" stroke-linecap="round" />

      <!-- Sparkle stars -->
      <path d="M36 62 L40 72 L50 76 L40 80 L36 90 L32 80 L22 76 L32 72 Z" fill="#FFE58A" stroke="#21162B" stroke-width="2.5" stroke-linejoin="round" />
      <path d="M188 46 L191 53 L198 56 L191 59 L188 66 L185 59 L178 56 L185 53 Z" fill="#FF557C" stroke="#21162B" stroke-width="2" stroke-linejoin="round" />
    </svg>
  `,
})
export class MascotSnackComponent {
  readonly bgColor = input<string>('#FFE58A');
  readonly label = input<string>('TRUElabel food detective mascot');
}
