set -e
U=app/src/main/java/com/dawray/edity/ui
case $1 in
 nodune) sed -i 's/drawPath(dune, EdityColors[.A-Za-z]*)/Unit/' $U/components/Dawn.kt;;
 nosky) sed -i 's/drawRect(sky)/drawRect(EdityColors.Navy)/' $U/components/Dawn.kt;;
 noserif) cp app/src/main/res/font/inter.ttf app/src/main/res/font/instrument_serif.ttf;;
 stilledi) sed -i 's/initialValue = \([^,]*\), targetValue = [^,]*,/initialValue = \1, targetValue = \1,/' $U/components/Edi.kt;;
esac
git diff --stat
