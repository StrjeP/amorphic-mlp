# names.sh: how the demo prints the names of things. The code, the JSON and the records keep whole addresses, such as
# pkg:support/policy@1.4?model=gpt-oss-120b; what is printed says "policy 1.4 (gpt-oss-120b)". For sourcing.

# Turns addresses into names, wherever they are in the text.
plain_names() {
  sed -E \
    -e 's#tickets of pkg:evals/[^ ,;.]+(\.[0-9][^ ,;.]*)?#test tickets#g' \
    -e 's#pkg:instance/([a-z-]+)-([0-9.]+)-[0-9a-f]{12}#\1 \2 (prompt)#g' \
    -e 's#pkg:instance/([a-z-]+)-([0-9.]+)\?host=[a-z-]+#\1 \2 (code)#g' \
    -e 's#pkg:[a-z]+/([a-z-]+)@([0-9]+\.[0-9]+)\?lang=java#\1 \2 (code)#g' \
    -e 's#pkg:[a-z]+/([a-z-]+)@([0-9]+\.[0-9]+)\?model=([a-z0-9.-]*[a-z0-9])#\1 \2 (\3)#g' \
    -e 's#pkg:[a-z]+/([a-z-]+)@([0-9]+\.[0-9]+)#\1 \2#g' \
    -e 's#pkg:[a-z]+/([a-z0-9.-]*[a-z0-9])#\1#g' \
    -e 's#(^|[ (])([a-z-]+)@([0-9]+\.[0-9]+)#\1\2 \3#g'
}

# The same for a list of what was added to a catalogue, saying what kind of thing each is.
added_names() {
  sed -E \
    -e 's#pkg:catalogue/support-workshop, change ([0-9]+)#in the workshop, change \1#' \
    -e 's#pkg:catalogue/support, change ([0-9]+)#in the catalogue, change \1#' \
    -e 's#: pkg:outcome/#: the recipe pkg:outcome/#' \
    -e 's#: pkg:schema/#: the format pkg:schema/#' \
    -e 's#: pkg:support/([a-z-]+)$#: what the step \1 is for#' \
    -e 's#: pkg:support/#: the step pkg:support/#' | plain_names
}
