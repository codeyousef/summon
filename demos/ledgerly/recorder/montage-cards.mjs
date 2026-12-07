// Intro and outro cards for the combined montage, rendered on the same Summon stage as the clips.
import { startServer, Recorder } from './lib.mjs';

const server = await startServer('js', 4301);
try {
  const intro = await new Recorder('00-montage-intro', server.base).open();
  await intro.title('Summon 0.9', 'One Kotlin codebase.|*Seven things it does for you.*',
    'Kotlin Multiplatform UI · JVM SSR · JS · WASM');
  await intro.stage('cursor', -200, -200);
  await intro.startCapture();
  await intro.wait(3600);
  console.log(await intro.stopAndEncode());

  const outro = await new Recorder('99-montage-outro', server.base).open();
  await outro.title('Summon 0.9', 'Build it *with Summon*',
    'Adaptive UI · Passkeys · Query cache · Forms · Suspense · Snapshots · Cross-window');
  await outro.stage('cursor', -200, -200);
  await outro.startCapture();
  await outro.wait(4200);
  console.log(await outro.stopAndEncode());
} finally {
  server.stop();
}
