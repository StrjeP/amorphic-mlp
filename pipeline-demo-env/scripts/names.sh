# names.sh: turns the addresses the app answers with into names a newcomer can read. Sourced by demo.
# JSON and the records keep the addresses: this is only for what is printed.

plain_names() {
  sed -E \
    -e 's#(complete|deduplicated) failed on ([^ ,]+), found by#\2 was not \1, by the check in#g' \
    -e 's#pkg:dataset/daily-sales-report\?id=##g' \
    -e 's#pkg:catalogue/pipeline-workshop#the workshop#g' \
    -e 's#pkg:catalogue/pipeline#the catalogue#g' \
    -e 's#pkg:(outcome|location|pipeline|schema)/##g' \
    -e 's#\?lang=java##g' \
    -e 's#([a-z])@([0-9]+\.[0-9]+)#\1 \2#g'
}

# The same for a list of what was published, each saying what kind of thing it is.
published_names() {
  sed -E \
    -e 's#pkg:schema/#the format #g' \
    -e 's#pkg:pipeline/([a-z-]+)@([0-9.]+)\?lang=java#the step \1 \2#g' \
    -e 's#pkg:pipeline/([a-z-]+)#the contract of the step \1#g' \
    -e 's#pkg:location/#the place #g' \
    -e 's#pkg:outcome/#the outcome #g' | plain_names
}
