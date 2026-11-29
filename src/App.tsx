import { useState } from 'react';
import { Check, Copy, FileCode2, FolderOpen } from 'lucide-react';

import settingsGradleRaw from '../settings.gradle.kts?raw';
import rootBuildGradleRaw from '../build.gradle.kts?raw';
import gradlePropsRaw from '../gradle.properties?raw';
import gradleWrapperPropsRaw from '../gradle/wrapper/gradle-wrapper.properties?raw';
import appBuildGradleRaw from '../app/build.gradle.kts?raw';
import manifestRaw from '../app/src/main/AndroidManifest.xml?raw';
import stringsRaw from '../app/src/main/res/values/strings.xml?raw';
import themesRaw from '../app/src/main/res/values/themes.xml?raw';
import colorsRaw from '../app/src/main/res/values/colors.xml?raw';
import gameModelsRaw from '../app/src/main/java/com/manuganu/runner/game/GameModels.kt?raw';
import gameEngineRaw from '../app/src/main/java/com/manuganu/runner/game/GameEngine.kt?raw';
import shaderProgramRaw from '../app/src/main/java/com/manuganu/runner/render/ShaderProgram.kt?raw';
import meshFactoryRaw from '../app/src/main/java/com/manuganu/runner/render/MeshFactory.kt?raw';
import gameRendererRaw from '../app/src/main/java/com/manuganu/runner/render/GameRenderer.kt?raw';
import soundEffectsRaw from '../app/src/main/java/com/manuganu/runner/audio/SoundEffects.kt?raw';
import gameSurfaceViewRaw from '../app/src/main/java/com/manuganu/runner/ui/GameSurfaceView.kt?raw';
import mainActivityRaw from '../app/src/main/java/com/manuganu/runner/MainActivity.kt?raw';
import gitignoreRaw from '../.gitignore?raw';
import readmeRaw from '../README.md?raw';

interface ProjectFile {
  path: string;
  group: string;
  content: string;
}

const PROJECT_FILES: ProjectFile[] = [
  { path: 'app/src/main/java/com/manuganu/runner/MainActivity.kt', group: 'Kotlin Source', content: mainActivityRaw },
  { path: 'app/src/main/java/com/manuganu/runner/ui/GameSurfaceView.kt', group: 'Kotlin Source', content: gameSurfaceViewRaw },
  { path: 'app/src/main/java/com/manuganu/runner/game/GameModels.kt', group: 'Kotlin Source', content: gameModelsRaw },
  { path: 'app/src/main/java/com/manuganu/runner/game/GameEngine.kt', group: 'Kotlin Source', content: gameEngineRaw },
  { path: 'app/src/main/java/com/manuganu/runner/render/ShaderProgram.kt', group: 'OpenGL ES Renderer', content: shaderProgramRaw },
  { path: 'app/src/main/java/com/manuganu/runner/render/MeshFactory.kt', group: 'OpenGL ES Renderer', content: meshFactoryRaw },
  { path: 'app/src/main/java/com/manuganu/runner/render/GameRenderer.kt', group: 'OpenGL ES Renderer', content: gameRendererRaw },
  { path: 'app/src/main/java/com/manuganu/runner/audio/SoundEffects.kt', group: 'Audio', content: soundEffectsRaw },
  { path: 'app/src/main/AndroidManifest.xml', group: 'Android Resources', content: manifestRaw },
  { path: 'app/src/main/res/values/themes.xml', group: 'Android Resources', content: themesRaw },
  { path: 'app/src/main/res/values/strings.xml', group: 'Android Resources', content: stringsRaw },
  { path: 'app/src/main/res/values/colors.xml', group: 'Android Resources', content: colorsRaw },
  { path: 'settings.gradle.kts', group: 'Gradle Setup', content: settingsGradleRaw },
  { path: 'build.gradle.kts', group: 'Gradle Setup', content: rootBuildGradleRaw },
  { path: 'gradle.properties', group: 'Gradle Setup', content: gradlePropsRaw },
  { path: 'gradle/wrapper/gradle-wrapper.properties', group: 'Gradle Setup', content: gradleWrapperPropsRaw },
  { path: 'app/build.gradle.kts', group: 'Gradle Setup', content: appBuildGradleRaw },
  { path: '.gitignore', group: 'Repository', content: gitignoreRaw },
  { path: 'README.md', group: 'Repository', content: readmeRaw },
];

export default function App() {
  const [selectedPath, setSelectedPath] = useState<string>(PROJECT_FILES[0].path);
  const [copiedPath, setCopiedPath] = useState<string | null>(null);
  const [activeGroup, setActiveGroup] = useState<string>('All');

  const groups = ['All', 'Kotlin Source', 'OpenGL ES Renderer', 'Audio', 'Android Resources', 'Gradle Setup', 'Repository'];
  const visibleFiles = activeGroup === 'All'
    ? PROJECT_FILES
    : PROJECT_FILES.filter((f) => f.group === activeGroup);

  const selectedFile = PROJECT_FILES.find((f) => f.path === selectedPath) ?? PROJECT_FILES[0];

  const handleCopy = async () => {
    await navigator.clipboard.writeText(selectedFile.content);
    setCopiedPath(selectedFile.path);
    setTimeout(() => setCopiedPath(null), 1600);
  };

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100 flex flex-col">
      <header className="flex items-center justify-between gap-8 px-6 py-4 border-b border-slate-800">
        <span className="text-lg font-bold tracking-tight text-white whitespace-nowrap shrink-0">
          Manuganu Runner
        </span>
        <nav className="hidden md:flex items-center gap-6 text-sm text-slate-400">
          <span className="whitespace-nowrap shrink-0">com.manuganu.runner</span>
          <span aria-hidden="true">·</span>
          <span className="whitespace-nowrap shrink-0">Kotlin + OpenGL ES 2.0</span>
          <span aria-hidden="true">·</span>
          <span className="whitespace-nowrap shrink-0">SDK 35 / Min 24</span>
        </nav>
        <button
          type="button"
          onClick={handleCopy}
          className="inline-flex items-center gap-2 px-4 py-2 text-xs font-semibold text-slate-950 bg-amber-400 hover:bg-amber-300 rounded-lg transition-colors whitespace-nowrap shrink-0"
        >
          {copiedPath === selectedFile.path ? <Check className="w-4 h-4" /> : <Copy className="w-4 h-4" />}
          <span>{copiedPath === selectedFile.path ? 'Copied File' : 'Copy Current File'}</span>
        </button>
      </header>

      <div className="flex-1 grid grid-cols-1 lg:grid-cols-[340px_1fr] min-h-0">
        <aside className="border-r border-slate-800 bg-slate-900/50 flex flex-col min-h-0">
          <div className="p-4 border-b border-slate-800">
            <div className="flex items-center gap-2 text-sm font-semibold text-slate-200 mb-3">
              <FolderOpen className="w-4 h-4 text-amber-400" />
              <span>Android Studio Project Files</span>
            </div>
            <div className="flex flex-wrap gap-1.5">
              {groups.map((grp) => (
                <button
                  key={grp}
                  type="button"
                  onClick={() => setActiveGroup(grp)}
                  className={`px-2.5 py-1 text-xs font-medium rounded-md transition-colors whitespace-nowrap ${
                    activeGroup === grp
                      ? 'bg-amber-400 text-slate-950'
                      : 'bg-slate-800 text-slate-300 hover:bg-slate-700'
                  }`}
                >
                  {grp}
                </button>
              ))}
            </div>
          </div>

          <div className="flex-1 overflow-y-auto p-2 space-y-1">
            {visibleFiles.map((file) => {
              const active = file.path === selectedFile.path;
              const fileName = file.path.split('/').pop() ?? file.path;
              return (
                <button
                  key={file.path}
                  type="button"
                  onClick={() => setSelectedPath(file.path)}
                  className={`w-full text-left px-3 py-2 rounded-lg transition-colors flex items-start gap-2.5 ${
                    active
                      ? 'bg-slate-800 text-amber-300 border border-slate-700'
                      : 'text-slate-300 hover:bg-slate-800/60 border border-transparent'
                  }`}
                >
                  <FileCode2 className="w-4 h-4 mt-0.5 shrink-0 opacity-80" />
                  <div className="min-w-0">
                    <div className="text-xs font-semibold truncate">{fileName}</div>
                    <div className="text-[11px] text-slate-400 truncate font-mono">{file.path}</div>
                  </div>
                </button>
              );
            })}
          </div>
        </aside>

        <main className="flex flex-col min-w-0 min-h-0 bg-slate-950">
          <div className="px-6 py-3 border-b border-slate-800 flex items-center justify-between gap-4 bg-slate-900/30">
            <div className="min-w-0">
              <div className="text-xs text-slate-400">
                {selectedFile.group} <span aria-hidden="true">·</span> {selectedFile.content.split('\n').length} lines
              </div>
              <div className="text-sm font-mono text-slate-100 truncate">{selectedFile.path}</div>
            </div>
          </div>
          <div className="flex-1 overflow-auto p-6">
            <pre className="text-xs leading-6 font-mono text-slate-200 whitespace-pre">
              {selectedFile.content}
            </pre>
          </div>
        </main>
      </div>
    </div>
  );
}
