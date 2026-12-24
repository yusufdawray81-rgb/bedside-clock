#!/usr/bin/env bash
# Makes the clips for the emulator test: a computer voice with pauses and a
# repeated line, and a "reference" with a cut every 1.3 s. No real footage.
set -euo pipefail
cd "$1"
say() { flite -voice slt -t "$2" -o "$1.wav"; }
say a "Here are the three habits that changed my whole year."
say b "Spend one hour every morning reading."
say c "Spend one hour every morning reading a good book."
say d "Write down your goals before you go to sleep."
say e "And go for a long walk outside in the sun."
gap() { ffmpeg -v error -y -f lavfi -i anullsrc=r=16000:cl=mono -t "$1" "gap$1.wav"; }
gap 1.5; gap 2.2; gap 1.8
printf "file '%s.wav'\n" gap1.5 a gap1.8 b gap2.2 c gap1.5 d gap1.8 e gap1.5 > list.txt
# A little fan noise behind the voice, for the noise remover to take out.
ffmpeg -v error -y -f concat -safe 0 -i list.txt -f lavfi -i "anoisesrc=c=pink:r=48000:a=0.012" \
  -filter_complex "[0:a]aresample=48000[v];[v][1:a]amix=inputs=2:duration=first:normalize=0" -ac 2 voice.wav
len=$(ffprobe -v error -show_entries format=duration -of csv=p=0 voice.wav)
ffmpeg -v error -y -f lavfi -i "gradients=s=1080x1920:r=30:c0=0x33506b:c1=0x8a6f5a:speed=0.02:d=$len" -i voice.wav \
  -vf "drawgrid=w=270:h=240:t=3:c=white@0.25,noise=alls=6:allf=t" -c:v libx264 -preset veryfast -pix_fmt yuv420p -c:a aac -shortest raw.mp4

# What newer phones film by default: 10-bit HDR.
ffmpeg -v error -y -i raw.mp4 -t 8 -c:v libx265 -preset ultrafast -pix_fmt yuv420p10le -tag:v hvc1 \
  -x265-params "log-level=error:colorprim=bt2020:transfer=arib-std-b67:colormatrix=bt2020nc" -color_primaries bt2020 -color_trc arib-std-b67 -colorspace bt2020nc -c:a copy hdr.mp4

font=$(fc-match -f '%{file}' 'DejaVu Sans:bold')
words=("three words here" "one more hour" "read a book" "before you sleep" "go for walks" "every single day" "keep it simple" "follow along now")
colours=(0x33506b 0x8a6f5a 0x2f5d50 0x6b3350 0x50506b 0x7a5a2f 0x2f4a7a 0x5a2f2f)
: > shots.txt
for i in "${!words[@]}"; do
  ffmpeg -v error -y -f lavfi -i "color=c=${colours[$i]}:s=720x1280:r=30:d=1.3" \
    -vf "drawgrid=w=$((90 + (i % 2) * 40)):h=160:t=4:c=white@0.4,drawtext=fontfile=$font:text='${words[$i]}':fontsize=54:fontcolor=white:borderw=4:bordercolor=black:x=(w-tw)/2:y=h*0.745-th/2" \
    -c:v libx264 -preset veryfast -pix_fmt yuv420p "shot$i.mp4"
  echo "file 'shot$i.mp4'" >> shots.txt
done
ffmpeg -v error -y -f concat -safe 0 -i shots.txt -f lavfi -i "sine=f=220:r=48000" -c:v copy -c:a aac -shortest reference.mp4
ls -la raw.mp4 reference.mp4
