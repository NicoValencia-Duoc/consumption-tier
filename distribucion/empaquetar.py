"""Construcción nativa interna de THE MAW 1.0.0. No publica ni instala."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import platform
import plistlib
import re
import shutil
import struct
import subprocess
import sys
import tempfile
import uuid
import xml.etree.ElementTree as ET
import zipfile

ROOT = Path(__file__).resolve().parents[1]
VERSION = '1.0.0'
NAME = 'THE-MAW'
IDENTITY = 'consumption.themaw'
UPGRADE_UUID = str(uuid.uuid5(uuid.NAMESPACE_DNS, IDENTITY))
MODULES = 'java.desktop,java.logging,java.net.http,java.xml,jdk.unsupported,java.sql,jdk.jfr,jdk.unsupported.desktop'
DEST = {'windows-x64': ('Windows', 'x64'), 'linux-x64': ('Linux', 'x64'),
        'macos-x64': ('Darwin', 'x64'), 'macos-arm64': ('Darwin', 'arm64')}
DESCRIPTION = 'Biblioteca personal de juegos, libros, peliculas y series'


def require(ok, message):
    if not ok:
        raise RuntimeError(message)


def digest(data):
    return hashlib.sha256(data).hexdigest()


def sha(path):
    return digest(path.read_bytes())


def run(args, log=None):
    args = list(map(str, args))
    print('+', subprocess.list2cmdline(args), flush=True)
    result = subprocess.run(args, cwd=ROOT, stdout=subprocess.PIPE, stderr=subprocess.STDOUT)
    if log:
        log.write_bytes(result.stdout)
    print(result.stdout.decode('utf-8', errors='replace'), flush=True)
    result.check_returncode()
    return result.stdout


def host():
    arch = platform.machine().lower()
    return platform.system(), {'amd64': 'x64', 'x86_64': 'x64', 'aarch64': 'arm64', 'arm64': 'arm64'}.get(arch, arch)


def check_host(target):
    require(host() == DEST[target], f'Destino {target} incompatible con host {host()}; no se permite compilacion cruzada.')
    require(not hasattr(os, 'geteuid') or os.geteuid() != 0, 'Ejecutar sin root.')


def resources():
    rows = [line.split('\t') for line in (ROOT/'distribucion/recursos.tsv').read_text(encoding='utf-8').splitlines()]
    require(len({r for h, n, r in rows}) == len(rows), 'Manifiesto de recursos duplicado')
    for h, n, r in rows:
        p = ROOT/r
        require(p.is_file() and p.stat().st_size == int(n) and sha(p) == h, f'Recurso ausente o alterado: {r}')
    require(len([r for h,n,r in rows if r.endswith('.mp3')]) == 12, 'Se requieren doce pistas')
    return rows


WINDOWS_EQUIVALENT_SKIPS = frozenset({
    'consumption.data.AbandonoAutomaticoTest#permisosRealesConservanLoteYDisco',
    'consumption.data.ExportacionCsvMccTest#enlaceArchivo',
    'consumption.data.ExportacionCsvMccTest#enlaceCarpeta',
    'consumption.data.ExportadorFichaPngTest#permisosReales',
    'consumption.data.F2RespaldoManualTest#enlaceSimbolicoYPadreInterno',
    'consumption.data.F2RespaldoManualTest#permisosRealesYTemporales',
    'consumption.data.F2RestauracionZipTest#permisosReales',
    'consumption.data.F3RegistroErroresTest#enlaceDuroRechazado',
    'consumption.data.F3RegistroErroresTest#enlacesSimbolicosRechazados',
    'consumption.data.F3RegistroErroresTest#permisosPosixReales',
})


def verify_tests(directory):
    expected = (ROOT/'distribucion/junit-325.txt').read_text(encoding='utf-8').splitlines()
    require(len(expected) == len(set(expected)) == 325, 'Referencia JUnit invalida')
    require(WINDOWS_EQUIVALENT_SKIPS <= set(expected), 'Referencia de omisiones invalida')
    allowed = WINDOWS_EQUIVALENT_SKIPS if host() == DEST['windows-x64'] else frozenset()
    ids, skipped = [], []
    totals = dict(tests=0, failures=0, errors=0, skipped=0)
    for file in sorted(directory.glob('TEST-*.xml')):
        tree = ET.parse(file).getroot()
        require(tree.tag == 'testsuite', f'Informe JUnit invalido: {file.name}')
        counts = dict(tests=0, failures=0, errors=0, skipped=0)
        for case in tree.findall('testcase'):
            identifier = case.attrib['classname']+'#'+case.attrib['name']
            ids.append(identifier)
            counts['tests'] += 1
            outcomes = [node for node in case if node.tag in ('failure', 'error', 'skipped')]
            require(len(outcomes) <= 1, f'Resultado JUnit ambiguo: {identifier}')
            if outcomes:
                outcome = outcomes[0]
                key = {'failure':'failures', 'error':'errors', 'skipped':'skipped'}[outcome.tag]
                counts[key] += 1
                if key == 'skipped':
                    require(identifier in allowed, f'Omision no autorizada: {identifier}')
                    require(outcome.get('type') == 'org.opentest4j.TestAbortedException',
                            f'Omision no corresponde a una prueba abortada: {identifier}')
                    skipped.append(identifier)
        require(all(int(tree.attrib[k]) == counts[k] for k in counts),
                f'Contadores JUnit incoherentes: {file.name}')
        for k in totals:
            totals[k] += counts[k]
    require(sorted(ids) == sorted(expected) and totals['tests'] == 325
            and totals['failures'] == totals['errors'] == 0,
            f'Regresion no conforme: {totals}')
    return {**totals, 'passed': totals['tests'] - totals['skipped'],
            'skipped_ids': sorted(skipped),
            'equivalent_coverage_reference': 'C37-W01 / maestro 2.85-2.88 / Linux 2.83'
                if skipped else None}


def native_kind(data):
    if data.startswith(b'\x7fELF\x02\x01') and len(data) >= 20:
        return ('Linux', {62:'x64',183:'arm64'}.get(struct.unpack_from('<H',data,18)[0], 'unknown'))
    if data.startswith(b'MZ') and len(data) >= 64:
        offset = struct.unpack_from('<I',data,60)[0]
        if data[offset:offset+4] == b'PE\0\0' and len(data) >= offset+6:
            return ('Windows', {0x8664:'x64',0xaa64:'arm64'}.get(struct.unpack_from('<H',data,offset+4)[0], 'unknown'))
    if data[:4] in (b'\xcf\xfa\xed\xfe', b'\xfe\xed\xfa\xcf') and len(data) >= 8:
        endian = '<' if data[:4] == b'\xcf\xfa\xed\xfe' else '>'
        return ('Darwin', {0x01000007:'x64',0x0100000c:'arm64'}.get(struct.unpack_from(endian+'I',data,4)[0], 'unknown'))
    return ('unknown','unknown')


def verify_jar(jar, target):
    rows = resources()
    with zipfile.ZipFile(jar) as z:
        names = [n for n in z.namelist() if not n.endswith('/')]
        require(len(names) == len(set(names)), 'Entradas duplicadas')
        require('Main-Class: consumption.Launcher' in z.read('META-INF/MANIFEST.MF').decode(), 'Main-Class incorrecta')
        expected_music = {r.removeprefix('src/main/resources/') for h,n,r in rows if r.endswith('.mp3')}
        require({n for n in names if n.lower().endswith('.mp3')} == expected_music, 'Biblioteca musical incorrecta')
        for h,n,r in rows:
            if r.startswith('src/main/resources/') or r in ('LICENSE.txt','AVISOS_TERCEROS.txt') or r.startswith('licencias/'):
                entry = r.removeprefix('src/main/resources/')
                require(digest(z.read(entry)) == h, f'Contenido JAR incorrecto: {entry}')
        nativos = {n: native_kind(z.read(n)) for n in names if n.lower().endswith(('.so','.dll','.dylib','.jnilib'))}
        require(nativos and all(v == DEST[target] for v in nativos.values()), f'Nativos incorrectos: {nativos}')
    return {'sha256':sha(jar), 'bytes':jar.stat().st_size, 'entries':len(names), 'music':len(expected_music), 'natives':nativos}


def jdk(target, evidence):
    home = Path(os.environ['JAVA_HOME']).resolve()
    suffix = '.exe' if target.startswith('windows') else ''
    tools = {n:home/'bin'/(n+suffix) for n in ('java','jpackage')}
    info = run([tools['java'], '-XshowSettings:properties','-version'], evidence/'java.txt').decode(errors='replace')
    require(re.search(r'java\.specification\.version\s*=\s*21\s*$',info,re.M), 'JDK 21 requerido')
    require(native_kind(tools['java'].read_bytes()) == DEST[target], 'Arquitectura JDK incorrecta o binario no monoc arquitectura')
    run([tools['jpackage'],'--version'], evidence/'jpackage.txt')
    require((home/'legal').is_dir(), 'Avisos del runtime no disponibles')
    return tools,home


def docs(destination, home):
    destination.mkdir(parents=True,exist_ok=True)
    for source in (ROOT/'portable/LEEME.txt',ROOT/'LICENSE.txt',ROOT/'AVISOS_TERCEROS.txt'):
        shutil.copy2(source,destination/source.name)
    shutil.copytree(ROOT/'licencias',destination/'licencias')
    if platform.system() == 'Linux':
        copyright_file = Path('/usr/share/doc/openjdk-21-jdk/copyright')
        if copyright_file.is_file() and 'Debian' in (home/'release').read_text(errors='replace'):
            shutil.copy2(copyright_file,destination/'licencias/OpenJDK-Debian-copyright.txt')


def tree_hashes(directory):
    return {str(f.relative_to(directory)).replace(os.sep,'/'):sha(f) for f in directory.rglob('*') if f.is_file()}


def verify_image(image, target, jar, external_docs):
    if target.startswith('windows'):
        app, runtime, launch = image/'app', image/'runtime', image/(NAME+'.exe')
        jvm = runtime/'bin/server/jvm.dll'
    elif target.startswith('macos'):
        app, runtime, launch = image/'Contents/app', image/'Contents/runtime/Contents/Home', image/'Contents/MacOS'/NAME
        jvm = runtime/'lib/server/libjvm.dylib'
        with (image/'Contents/Info.plist').open('rb') as f:
            info = plistlib.load(f)
        require(info['CFBundleIdentifier'] == IDENTITY and info['CFBundleShortVersionString'] == VERSION, 'Identidad macOS incorrecta')
    else:
        app, runtime, launch = image/'lib/app', image/'lib/runtime', image/'bin'/NAME
        jvm = runtime/'lib/server/libjvm.so'
    require(sha(app/'THE-MAW.jar') == sha(jar), 'JAR empaquetado diferente')
    require(native_kind(launch.read_bytes()) == DEST[target] and native_kind(jvm.read_bytes()) == DEST[target], 'Lanzador/JVM incorrectos')
    require((runtime/'lib/modules').is_file() and (runtime/'legal').is_dir(), 'Runtime incompleto')
    require(tree_hashes(app/'documentacion') == tree_hashes(external_docs), 'Avisos externos incompletos')
    release = (runtime/'release').read_text(encoding='utf-8')
    match = re.search(r'^MODULES="([^"]+)"', release,re.M)
    require(match and set(MODULES.split(',')) <= set(match.group(1).split()), 'Modulos runtime incompletos')
    return {'launcher':str(launch.relative_to(image)), 'modules':match.group(1).split(), 'external_docs':len(tree_hashes(external_docs))}


def mac_icon(work):
    iconset = work/'THE-MAW.iconset'
    iconset.mkdir()
    source = ROOT/'src/main/resources/consumption/iconos/icono-app.png'
    for size in (16,32,128,256,512):
        for scale in (1,2):
            n = size*scale
            filename = f'icon_{size}x{size}'+('@2x' if scale==2 else '')+'.png'
            run(['sips','-z',n,n,source,'--out',iconset/filename])
    icon = work/'THE-MAW.icns'
    run(['iconutil','-c','icns',iconset,'-o',icon])
    require(icon.is_file(), 'ICNS no generado')
    return icon


def build(target, offline, debug=False):
    check_host(target)
    require(not debug or target.startswith('windows'), 'Debug solo Windows')
    resources()
    work = ROOT/'target/f5'
    # Maven clean elimina target: no guardar insumos ni logs alli antes de clean.
    mvn = shutil.which('mvn.cmd' if target.startswith('windows') else 'mvn')
    require(mvn, 'Maven no disponible')
    if target.startswith('windows') and not debug:
        require(shutil.which('candle.exe') and shutil.which('light.exe'), 'WiX 3 candle/light no disponibles en PATH')
    if target.startswith('macos'):
        require(all(shutil.which(t) for t in ('sips','iconutil','hdiutil')), 'Herramientas macOS ausentes')
    with tempfile.TemporaryDirectory(prefix='the-maw-f5-') as temp:
        staging=Path(temp)
        tools, home = jdk(target,staging)
        run([mvn,'--version'], staging/'maven-version.txt')
        try:
            run([mvn,'--batch-mode','--no-transfer-progress']+(['-o'] if offline else [])+['clean','verify'],staging/'maven.log')
        finally:
            evidence=work/'evidence'; evidence.mkdir(parents=True,exist_ok=True)
            for f in staging.iterdir():
                shutil.copy2(f,evidence/f.name)
    totals = verify_tests(ROOT/'target/surefire-reports')
    jar = ROOT/'target/THE-MAW.jar'
    jar_info = verify_jar(jar,target)
    # Guardar identidad de fuente real, no asumir que checkout contiene la base oficial.
    git = shutil.which('git')
    if git and (ROOT/'.git').exists():
        run([git,'rev-parse','HEAD'],evidence/'commit.txt')
        run([git,'status','--porcelain'],evidence/'git-status.txt')
    manifest = {}
    for directory, subdirs, files in os.walk(ROOT):
        subdirs[:] = [d for d in subdirs if d not in ('target','.git','__pycache__')]
        for filename in files:
            f=Path(directory)/filename
            manifest[f.relative_to(ROOT).as_posix()]=sha(f)
    (evidence/'source.json').write_text(json.dumps(manifest,indent=2),encoding='utf-8')
    entry = work/'input'; entry.mkdir(); shutil.copy2(jar,entry/jar.name)
    external_docs=entry/'documentacion'; docs(external_docs,home)
    icon = ROOT/'portable/icono.ico' if target.startswith('windows') else mac_icon(work) if target.startswith('macos') else ROOT/'src/main/resources/consumption/iconos/icono-app.png'
    common=['--name',NAME,'--app-version',VERSION,'--vendor','Arthych','--description',DESCRIPTION,'--icon',icon]
    mac=['--mac-package-identifier',IDENTITY,'--mac-package-name','THE MAW'] if target.startswith('macos') else []
    images=work/'images'; images.mkdir()
    run([tools['jpackage'],'--verbose','--type','app-image',*common,'--input',entry,'--main-jar',jar.name,'--main-class','consumption.Launcher','--add-modules',MODULES,'--dest',images,*mac]+(['--win-console'] if debug else []),evidence/'app-image.log')
    image=images/(NAME+'.app' if mac else NAME)
    image_info=verify_image(image,target,jar,external_docs)
    outputs=work/'packages'; outputs.mkdir()
    if target.startswith('windows'):
        for name in ('LEEME.txt','LICENSE.txt','AVISOS_TERCEROS.txt'):
            shutil.copy2(external_docs/name,image/name)
        shutil.copytree(external_docs/'licencias',image/'licencias')
        portable=outputs/f'{NAME}-{VERSION}-windows-x64.zip'
        with zipfile.ZipFile(portable,'w',zipfile.ZIP_DEFLATED,compresslevel=3) as z:
            for f in image.rglob('*'):
                if f.is_file(): z.write(f, f.relative_to(images).as_posix())
        with zipfile.ZipFile(portable) as z:
            expected={f.relative_to(images).as_posix():sha(f) for f in image.rglob('*') if f.is_file()}
            require({n:digest(z.read(n)) for n in z.namelist()}==expected,'ZIP portable no equivalente')
        options=['--type','msi','--win-upgrade-uuid',UPGRADE_UUID,'--win-menu','--win-menu-group','THE MAW','--win-shortcut','--win-per-user-install']
        extension='.msi'
    elif mac:
        options=['--type','dmg',*mac]; extension='.dmg'
    else:
        options=['--type','deb','--linux-package-name','the-maw','--linux-deb-maintainer','nico17valenciab@gmail.com','--linux-app-category','utils','--linux-menu-group','Utility','--linux-shortcut','--linux-package-deps','libgtk-3-0t64, libpangoft2-1.0-0, libfontconfig1, libgl1, libxxf86vm1, libc6 (>= 2.38)']; extension='.deb'
    if not debug:
        run([tools['jpackage'],'--verbose',*options,*common,'--app-image',image,'--dest',outputs],evidence/'installer.log')
        packages=list(outputs.glob('*'+extension)); require(len(packages)==1,'Instalador esperado no generado')
        package=packages[0]
        if mac:
            run(['hdiutil','verify',package],evidence/'dmg-verify.log')
        elif target=='linux-x64':
            run(['dpkg-deb','-I',package],evidence/'deb-info.txt')
            extracted=work/'extracted'; run(['dpkg-deb','-x',package,extracted])
            verify_image(extracted/'opt/the-maw',target,jar,external_docs)
    # MSI metadata and DMG mounted payload still require native inspection; no certification here.
    report={'target':target,'host':host(),'os':platform.platform(),'version':VERSION,'jdk_home':str(home),'tests':totals,'jar':jar_info,'image':image_info,'identity':IDENTITY,'upgrade_uuid':UPGRADE_UUID,'packages':{p.name:{'sha256':sha(p),'bytes':p.stat().st_size} for p in outputs.iterdir() if p.is_file()},'status':'debug_portable_only' if debug else 'generated_and_basic_inspection_not_certified','signature':'no requested signing or notarization'}
    (evidence/'report.json').write_text(json.dumps(report,indent=2),encoding='utf-8')
    print(json.dumps(report,indent=2))


def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('target',choices=DEST)
    parser.add_argument('--online',action='store_true',help='Permitir Maven online en runner autorizado; local offline por defecto')
    parser.add_argument('--debug',action='store_true')
    args=parser.parse_args()
    build(args.target,not args.online,args.debug)


if __name__=='__main__':
    try:
        main()
    except (RuntimeError, OSError, subprocess.CalledProcessError, KeyError, ValueError) as exc:
        print('ERROR:',exc,file=sys.stderr)
        sys.exit(1)
