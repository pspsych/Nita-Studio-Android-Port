#!/bin/bash
# Compila ffmpeg como ejecutable estático (musl) para Android y lo deja como lib/<abi>/libffmpeg.so
#   pip install ziglang==0.17.1 ; tools/build-ffmpeg.sh <carpeta_fuentes> <carpeta_salida> [abi...]
# Un binario estático no depende de la versión de Android: el mismo vale de la 7.0 a la más nueva.
set -e
HERE=$(cd "$(dirname "$0")" && pwd); SRC=$(realpath "$1"); OUT=$(realpath -m "$2"); shift 2; ABIS=${*:-arm64-v8a armeabi-v7a x86_64}
ZIG=${ZIG:-python3 -m ziglang}; J=${J:-$(nproc)}
for ABI in $ABIS; do
  case $ABI in
    arm64-v8a)   T=aarch64-linux-musl;     A=aarch64; CPU=armv8-a; H=aarch64-linux; MC="-mcpu=generic"; VPX=arm64-linux-gcc;;
    armeabi-v7a) T=arm-linux-musleabihf;   A=arm; CPU=armv7-a; H=arm-linux; MC="-mcpu=cortex_a9"; VPX=armv7-linux-gcc;;
    x86_64)      T=x86_64-linux-musl;      A=x86_64; CPU=x86-64; H=x86_64-linux; MC="-mcpu=x86_64_v2"; VPX=x86_64-linux-gcc;;
  esac
  W=$OUT/build-$ABI; P=$W/prefix; B=$W/bin; mkdir -p $B $P/lib/pkgconfig $OUT/$ABI
  printf '#!/bin/bash\nexec %s cc -target %s %s -fno-sanitize=all -Wno-date-time -Wno-error "$@"\n' "$ZIG" $T "$MC" > $B/cc
  printf '#!/bin/bash\nexec %s c++ -target %s %s -fno-sanitize=all -Wno-date-time -Wno-error "$@"\n' "$ZIG" $T "$MC" > $B/c++
  printf '#!/bin/bash\nexec %s ar "$@"\n' "$ZIG" > $B/ar; printf '#!/bin/bash\nexec %s ranlib "$@"\n' "$ZIG" > $B/ranlib
  chmod +x $B/*
  export CC=$B/cc CXX=$B/c++ AR=$B/ar RANLIB=$B/ranlib STRIP=true PKG_CONFIG_LIBDIR=$P/lib/pkgconfig CFLAGS="-O2" CXXFLAGS="-O2"
  cp -rn $SRC/{zlib,ogg,vorbis,opus,lame,x264,vpx,webp,ffmpeg} $W/ 2>/dev/null || true
  for c in $(find $W -name config.sub); do cp /usr/share/misc/config.sub $c; cp /usr/share/misc/config.guess $(dirname $c)/; done
  step(){ [ -f $W/.$1 ] && return 1; echo "== $ABI: $1"; return 0; }
  if step zlib; then (cd $W/zlib; CHOST=$H ./configure --static --prefix=$P; make -j$J libz.a; cp libz.a $P/lib; mkdir -p $P/include; cp zlib.h zconf.h $P/include; cp zlib.pc $P/lib/pkgconfig) >$W/zlib.log 2>&1; touch $W/.zlib; fi
  AC="--host=$H --prefix=$P --enable-static --disable-shared"
  for L in ogg vorbis opus; do if step $L; then (cd $W/$L; [ -x configure ] || autoreconf -fi; X=; [ $L = opus ] && X="--disable-doc --disable-extra-programs --disable-asm --disable-rtcd --disable-intrinsics"; [ $L = vorbis ] && { sed -i 's/-mno-ieee-fp//' configure; X="--with-ogg=$P --disable-examples --disable-docs"; }; ./configure $AC $X; make -j$J; make install) >$W/$L.log 2>&1; touch $W/.$L; fi; done
  if step lame; then (cd $W/lame; ./configure $AC --disable-frontend --disable-decoder --disable-gtktest; make -j$J; make install) >$W/lame.log 2>&1; touch $W/.lame; fi
  if step webp; then (cd $W/webp; [ -x configure ] || autoreconf -fi; ./configure $AC --disable-gl --disable-png --disable-jpeg --disable-tiff --disable-gif --disable-sdl --enable-libwebpmux --enable-libwebpdemux; make -j$J -C sharpyuv; make -j$J -C src; make -C sharpyuv install; make -C src install) >$W/webp.log 2>&1; touch $W/.webp; fi
  if step x264; then (cd $W/x264; X=; [ $A = arm ] && X=--disable-asm; AS=$CC; [ $A = x86_64 ] && AS=nasm; AS=$AS ./configure --host=$H --prefix=$P --enable-static --disable-cli --disable-opencl --enable-pic $X; make -j$J; make install) >$W/x264.log 2>&1; touch $W/.x264; fi
  if step vpx; then (cd $W/vpx; mkdir -p b; cd b; VT=generic-gnu; LD=$CC AS=nasm ../configure --target=$VT --prefix=$P --disable-examples --disable-tools --disable-docs --disable-unit-tests --enable-vp8 --enable-vp9 --enable-pic; make -j$J; make install) >$W/vpx.log 2>&1; touch $W/.vpx; fi
  $B/cc -O2 -c $HERE/sigsys.c -o $W/sigsys.o
  if step ffmpeg; then (cd $W/ffmpeg; X=; [ $A = arm ] && X="--disable-asm"
    ./configure --prefix=$P --enable-cross-compile --target-os=linux --arch=$A --cc=$CC --cxx=$CXX --ar=$AR --ranlib=$RANLIB --nm="nm" --strip=true --pkg-config=pkg-config --pkg-config-flags=--static \
      --extra-cflags="-I$P/include" --extra-ldflags="-L$P/lib -static -Wl,-z,max-page-size=16384" --extra-libs="$W/sigsys.o -lm" --enable-static --disable-shared --disable-doc --disable-debug --disable-ffplay --disable-ffprobe \
      --enable-gpl --enable-version3 --enable-zlib --enable-libx264 --enable-libmp3lame --enable-libvorbis --enable-libopus --enable-libvpx --enable-libwebp --disable-stripping $X
    make -j$J ffmpeg) >$W/ffmpeg.log 2>&1; touch $W/.ffmpeg; fi
  for t in ffmpeg; do llvm-strip -o $OUT/$ABI/lib$t.so $W/ffmpeg/$t; done   # apt install llvm
  ls -la $OUT/$ABI
done
