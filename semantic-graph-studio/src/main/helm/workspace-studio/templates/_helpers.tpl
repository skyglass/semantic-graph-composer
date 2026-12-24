{{/* The name of every object of the release. */}}
{{- define "workspace-studio.name" -}}
{{- .Release.Name | trunc 63 | trimSuffix "-" -}}
{{- end -}}

{{- define "workspace-studio.labels" -}}
app.kubernetes.io/name: workspace-studio
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
{{- end -}}

{{- define "workspace-studio.selector" -}}
app.kubernetes.io/name: workspace-studio
app.kubernetes.io/instance: {{ .Release.Name }}
{{- end -}}
